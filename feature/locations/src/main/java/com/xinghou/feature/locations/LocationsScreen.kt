package com.xinghou.feature.locations

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xinghou.core.designsystem.component.autoFitSp
import com.xinghou.core.designsystem.component.fitSp
import com.xinghou.core.designsystem.component.pressScale
import com.xinghou.core.designsystem.scene.HeroScene
import com.xinghou.core.designsystem.scene.LegacyHeroScene
import com.xinghou.core.designsystem.theme.TabularNumbers
import com.xinghou.core.designsystem.theme.XinghouLineHeight
import com.xinghou.core.designsystem.theme.XinghouTokens
import com.xinghou.core.designsystem.theme.XinghouType
import com.xinghou.core.designsystem.theme.heroPalette
import com.xinghou.core.domain.TemperatureFormatter
import com.xinghou.core.domain.destinations.DestinationSearch
import com.xinghou.core.domain.destinations.FeaturedDestinations
import com.xinghou.core.domain.destinations.SearchScope
import com.xinghou.core.domain.destinations.SavedDestinations
import com.xinghou.core.domain.repository.SettingsRepository
import com.xinghou.core.domain.repository.WeatherRepository
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.TemperatureUnit
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 目的地管理页：整卡天气背景，右上仅恢复默认，左滑卡片露出删除按钮。 */
@Composable
fun LocationsRoute(
    weatherRepository: WeatherRepository,
    settingsRepository: SettingsRepository,
    onBack: () -> Unit,
    onSelected: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bodies by weatherRepository.observeBodies().collectAsStateWithLifecycle(initialValue = emptyList())
    val selected by weatherRepository.observeSelectedBody().collectAsStateWithLifecycle(initialValue = null)
    val savedIds by weatherRepository.observeSavedBodyIds().collectAsStateWithLifecycle(initialValue = emptyList())
    val unit by settingsRepository.observeTemperatureUnit().collectAsStateWithLifecycle(initialValue = TemperatureUnit.CELSIUS)
    var query by remember { mutableStateOf("") }
    var showResetConfirm by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val palette = selected?.let { heroPalette(it) }
    val duplicateNames = remember(bodies) { duplicateNameSet(bodies) }
    val savedBodies = remember(bodies, savedIds) {
        val byId = bodies.associateBy { it.id }
        savedIds.mapNotNull { id -> byId[id] }
    }
    val featuredIds = remember(bodies) { FeaturedDestinations.order(bodies).map { it.id }.toSet() }
    val savedSet = remember(savedIds) { savedIds.toSet() }
    val filtered = remember(bodies, savedBodies, query, savedSet, featuredIds) {
        val q = query.trim()
        if (q.isEmpty()) savedBodies
        else DestinationSearch.search(bodies, q, SearchScope.ALL, savedSet, featuredIds).map { it.body }
    }
    val background = remember(palette) {
        if (palette == null) Brush.verticalGradient(listOf(XinghouTokens.ContentTop, XinghouTokens.ContentBottom))
        else Brush.verticalGradient(listOf(palette.contentTop, palette.contentMid, palette.contentBottom))
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(background),
    ) {
        // 参考图 04_city_manage.png：管理页背景是全屏天气场景。
        // 用当前选中目的地的 HeroScene 作整页底图，上方叠可读性 scrim（顶部透出场景、底部压稳列表）。
        selected?.let { sel ->
            val bgPalette = remember(sel.condition, sel.scene) { heroPalette(sel) }
            Box(modifier = Modifier.fillMaxSize()) {
                HeroScene(
                    body = sel,
                    phase = 0f,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                0f to bgPalette.contentTop.copy(alpha = XinghouTokens.ManageSceneScrimTopAlpha),
                                0.55f to bgPalette.contentMid.copy(alpha = XinghouTokens.ManageSceneScrimMidAlpha),
                                1f to bgPalette.contentBottom.copy(alpha = XinghouTokens.ManageSceneScrimBottomAlpha),
                            ),
                        ),
                )
            }
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = XinghouTokens.TopBarHeight)
                .padding(horizontal = XinghouTokens.PageHorizontalPadding),
        ) {
            val fontScale = LocalDensity.current.fontScale
            val titleSp = fitSp("目的地管理", (maxWidth - 180.dp).value.coerceAtLeast(80f), XinghouType.PageTitle.value, 9f, fontScale)
            val resetSp = fitSp("恢复默认", 68.dp.value, XinghouType.Body.value, 7f, fontScale)
            CircleIconButton(label = "关闭", onClick = onBack, modifier = Modifier.align(Alignment.CenterStart)) { CloseGlyph() }
            Text(
                text = "目的地管理",
                color = XinghouTokens.TextPrimary,
                fontSize = titleSp.sp,
                lineHeight = (titleSp * 1.25f).sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                modifier = Modifier.align(Alignment.Center),
            )
            Text(
                text = "恢复默认",
                color = XinghouTokens.TextPrimary,
                fontSize = resetSp.sp,
                lineHeight = (resetSp * 1.25f).sp,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .clickable { showResetConfirm = true }
                    .padding(horizontal = XinghouTokens.Space6, vertical = XinghouTokens.Space10),
            )
        }
        SearchField(
            query = query,
            onQueryChange = { query = it; notice = "" },
            modifier = Modifier.padding(horizontal = XinghouTokens.PageHorizontalPadding),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = XinghouTokens.PageHorizontalPadding, end = XinghouTokens.PageHorizontalPadding, top = XinghouTokens.Space14, bottom = XinghouTokens.Space6),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = if (query.isBlank()) "已添加目的地" else "搜索结果：${filtered.size} 处",
                color = palette?.textSecondary ?: XinghouTokens.TextSecondary,
                fontSize = XinghouType.Compact,
                lineHeight = XinghouLineHeight.Compact,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = "${savedIds.size} / ${SavedDestinations.MaxCount}",
                color = if (savedIds.size >= SavedDestinations.MaxCount) XinghouTokens.AccentOrange else palette?.textSecondary ?: XinghouTokens.TextSecondary,
                fontSize = XinghouType.Micro,
                lineHeight = XinghouLineHeight.Micro,
                style = TabularNumbers,
            )
        }
        if (notice.isNotBlank()) {
            Text(
                text = notice,
                color = XinghouTokens.AccentOrange,
                fontSize = XinghouType.Secondary,
                lineHeight = XinghouLineHeight.Secondary,
                modifier = Modifier.padding(horizontal = XinghouTokens.PageHorizontalPadding, vertical = XinghouTokens.Space4),
            )
        }
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(
                start = XinghouTokens.PageHorizontalPadding,
                end = XinghouTokens.PageHorizontalPadding,
                top = XinghouTokens.Space4,
                bottom = XinghouTokens.Space24,
            ),
            verticalArrangement = Arrangement.spacedBy(XinghouTokens.CardSpacing),
        ) {
            items(filtered, key = { it.id }) { body ->
                val isSaved = body.id in savedSet
                val label = destinationLabel(body, duplicateNames)
                Box(modifier = Modifier.animateItem()) {
                ManagedDestinationCard(
                    body = body,
                    label = label,
                    unit = unit,
                    isSaved = isSaved,
                    canRemove = isSaved && savedIds.size > 1,
                    onClick = {
                        if (!isSaved) {
                            if (savedIds.size >= SavedDestinations.MaxCount) {
                                notice = "最多添加 ${SavedDestinations.MaxCount} 个目的地，请先删除一个"
                            } else {
                                scope.launch {
                                    weatherRepository.addSavedBody(body.id)
                                    weatherRepository.selectBody(body.id)
                                    onSelected()
                                }
                            }
                        } else {
                            scope.launch {
                                weatherRepository.selectBody(body.id)
                                onSelected()
                            }
                        }
                    },
                    onRemove = {
                        scope.launch { weatherRepository.removeSavedBody(body.id) }
                    },
                )
                }
            }
            if (filtered.isEmpty()) {
                item(key = "empty") {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = XinghouTokens.Space32),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = if (query.isBlank()) "还没有添加目的地" else "未找到“${query.trim()}”",
                            color = XinghouTokens.TextPrimary,
                            fontSize = XinghouType.Body,
                            lineHeight = XinghouLineHeight.Body,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(XinghouTokens.Space8))
                        Text(
                            text = "试试：火星、木星、珠穆朗玛峰、黑洞、超新星、土卫六",
                            color = XinghouTokens.TextSecondary,
                            fontSize = XinghouType.Secondary,
                            lineHeight = XinghouLineHeight.Secondary,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
        }
    }
    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            containerColor = XinghouTokens.ContentTop,
            title = {
                Text("恢复默认列表", color = XinghouTokens.TextPrimary, fontSize = XinghouType.CardTitle)
            },
            text = {
                Text("将清空自定义列表并恢复 4 个默认目的地，是否继续？", color = XinghouTokens.TextSecondary, fontSize = XinghouType.Body)
            },
            confirmButton = {
                TextButton(onClick = {
                    showResetConfirm = false
                    query = ""
                    scope.launch { weatherRepository.resetSavedBodies() }
                }) { Text("恢复默认", color = XinghouTokens.AccentOrange) }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("取消", color = XinghouTokens.TextSecondary) }
            },
        )
    }
}

/** 添加目的地页：默认 16 个推荐；输入关键词检索全目录；最多添加 10 个目的地。 */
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
    val savedSet = remember(savedIds) { savedIds.toSet() }
    val capReached = savedIds.size >= SavedDestinations.MaxCount

    LaunchedEffect(Unit) {
        delay(320)
        focusRequester.requestFocus()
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
            .background(Brush.verticalGradient(listOf(XinghouTokens.ContentTop, XinghouTokens.ContentBottom)))
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(XinghouTokens.TopBarHeight)
                .padding(horizontal = XinghouTokens.PageHorizontalPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(XinghouTokens.Space10),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(XinghouTokens.SearchHeight)
                    .clip(RoundedCornerShape(XinghouTokens.SearchCorner))
                    .background(XinghouTokens.SearchFill),
                contentAlignment = Alignment.CenterStart,
            ) {
                BasicTextField(
                    value = query,
                    onValueChange = { query = it; notice = "" },
                    singleLine = true,
                    textStyle = TextStyle(
                        color = XinghouTokens.TextPrimary,
                        fontSize = XinghouType.Body,
                        lineHeight = XinghouLineHeight.Body,
                    ),
                    cursorBrush = SolidColor(XinghouTokens.AccentYellow),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .padding(start = XinghouTokens.Space40, end = if (query.isEmpty()) XinghouTokens.Space12 else XinghouTokens.Space40),
                    decorationBox = { inner ->
                        Box(modifier = Modifier.fillMaxWidth()) {
                            if (query.isEmpty()) {
                                Text(
                                    "搜索目的地",
                                    color = XinghouTokens.TextTertiary,
                                    fontSize = XinghouType.Body,
                                    lineHeight = XinghouLineHeight.Body,
                                )
                            }
                            inner()
                        }
                    },
                )
                SearchGlyph(modifier = Modifier.padding(start = XinghouTokens.Space14))
                if (query.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = XinghouTokens.Space12)
                            .size(XinghouTokens.Space24)
                            .clip(CircleShape)
                            .clickable { query = "" }
                            .semantics { contentDescription = "清除搜索" },
                        contentAlignment = Alignment.Center,
                    ) { ClearGlyph() }
                }
            }
            CircleIconButton(label = "关闭", onClick = onBack) { CloseGlyph() }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = XinghouTokens.PageHorizontalPadding, end = XinghouTokens.PageHorizontalPadding, top = XinghouTokens.Space12, bottom = XinghouTokens.Space8),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = if (query.isBlank()) "推荐目的地" else "全部目的地：${filtered.size} 处",
                color = XinghouTokens.TextSecondary,
                fontSize = XinghouType.Compact,
                lineHeight = XinghouLineHeight.Compact,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = "已添加 ${savedIds.size} / ${SavedDestinations.MaxCount}",
                color = if (capReached) XinghouTokens.AccentOrange else XinghouTokens.TextSecondary,
                fontSize = XinghouType.Micro,
                lineHeight = XinghouLineHeight.Micro,
                style = TabularNumbers,
            )
        }
        if (capReached || notice.isNotBlank()) {
            Text(
                text = notice.ifBlank { "已达 ${SavedDestinations.MaxCount} 个目的地上限，删除一个后再添加" },
                color = XinghouTokens.AccentOrange,
                fontSize = XinghouType.Secondary,
                lineHeight = XinghouLineHeight.Secondary,
                modifier = Modifier.padding(horizontal = XinghouTokens.PageHorizontalPadding, vertical = XinghouTokens.Space4),
            )
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(
                start = XinghouTokens.PageHorizontalPadding,
                end = XinghouTokens.PageHorizontalPadding,
                top = XinghouTokens.Space4,
                bottom = XinghouTokens.Space24,
            ),
            horizontalArrangement = Arrangement.spacedBy(XinghouTokens.GridGap),
            verticalArrangement = Arrangement.spacedBy(XinghouTokens.Space10),
        ) {
            items(filtered, key = { it.id }) { body ->
                val isSaved = body.id in savedSet
                DestinationPill(
                    label = destinationLabel(body, duplicateNames),
                    isSaved = isSaved,
                    enabled = isSaved || !capReached,
                    onClick = {
                        if (isSaved) {
                            scope.launch {
                                weatherRepository.selectBody(body.id)
                                onBack()
                            }
                        } else if (capReached) {
                            notice = "已达 ${SavedDestinations.MaxCount} 个目的地上限，请先删除一个"
                        } else {
                            scope.launch {
                                weatherRepository.addSavedBody(body.id)
                                weatherRepository.selectBody(body.id)
                                onBack()
                            }
                        }
                    },
                )
            }
            if (filtered.isEmpty()) {
                item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = XinghouTokens.Space32),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = "未找到“${query.trim()}”",
                            color = XinghouTokens.TextPrimary,
                            fontSize = XinghouType.Body,
                            lineHeight = XinghouLineHeight.Body,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(XinghouTokens.Space8))
                        Text(
                            text = "试试：火星、木星、珠穆朗玛峰、黑洞、超新星、土卫六",
                            color = XinghouTokens.TextSecondary,
                            fontSize = XinghouType.Secondary,
                            lineHeight = XinghouLineHeight.Secondary,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

private fun duplicateNameSet(bodies: List<CelestialBody>): Set<String> =
    bodies.groupingBy { it.cleanNameZh }.eachCount().filter { it.value > 1 }.keys

/** 名称唯一时用短名，重名时用「父天体 + 名称」；过长名称优先在空格处换行。 */
private fun destinationLabel(body: CelestialBody, duplicateNames: Set<String>): String {
    val raw = when {
        body.category.isNotBlank() -> body.displayTitle
        body.cleanNameZh in duplicateNames -> body.displayTitle
        else -> body.cleanNameZh
    }
    return if (raw.length > 10 && raw.contains(" ")) raw.replaceFirst(" ", "\n") else raw
}

@Composable
private fun ManagedDestinationCard(
    body: CelestialBody,
    label: String,
    unit: TemperatureUnit,
    isSaved: Boolean,
    canRemove: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit,
) {
    val palette = remember(body.condition, body.scene) { heroPalette(body) }
    val cardInteraction = remember { MutableInteractionSource() }
    val cardShape = RoundedCornerShape(XinghouTokens.CardCorner)
    val revealWidth = XinghouTokens.Space76
    val revealPx = with(LocalDensity.current) { revealWidth.toPx() }
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val compact = screenWidthDp < 360
    val labelSp = autoFitSp(label, if (compact) 96.dp else 132.dp, if (compact) XinghouType.Body.value else XinghouType.CardTitle.value, 8f)
    val conditionSp = autoFitSp(body.condition, if (compact) 96.dp else 130.dp, XinghouType.Secondary.value, 7f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(XinghouTokens.ManageCardHeight)
            .clip(cardShape)
            .background(XinghouTokens.RemoveFill),
    ) {
        if (isSaved) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(revealWidth)
                    .fillMaxHeight()
                    .clickable(enabled = canRemove, onClick = onRemove)
                    .semantics {
                        contentDescription = if (canRemove) "移除 $label" else "至少保留一个目的地"
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(XinghouTokens.Space44)
                        .clip(CircleShape)
                        .background(if (canRemove) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.size(XinghouTokens.Space16)) {
                        drawLine(
                            color = Color.White.copy(alpha = if (canRemove) 1f else 0.4f),
                            start = Offset(size.width * 0.2f, size.height * 0.5f),
                            end = Offset(size.width * 0.8f, size.height * 0.5f),
                            strokeWidth = XinghouTokens.GlyphStrokeExtra.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { translationX = offset.value }
                .clip(cardShape)
                .background(Brush.verticalGradient(listOf(palette.top, palette.mid, palette.bottom)))
                .pressScale(cardInteraction, pressedScale = 0.975f)
                .pointerInput(isSaved, canRemove, body.id) {
                    if (!isSaved || !canRemove) return@pointerInput
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            scope.launch {
                                val target = (offset.value + dragAmount).coerceIn(-revealPx, 0f)
                                offset.snapTo(target)
                            }
                        },
                        onDragEnd = {
                            scope.launch {
                                val target = if (offset.value < -revealPx * 0.4f) -revealPx else 0f
                                offset.animateTo(target, spring(dampingRatio = 0.85f, stiffness = 420f))
                            }
                        },
                        onDragCancel = {
                            scope.launch { offset.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = 420f)) }
                        },
                    )
                }
                .clickable(
                    interactionSource = cardInteraction,
                    indication = null,
                    onClick = {
                        if (offset.value != 0f && isSaved) {
                            scope.launch { offset.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = 420f)) }
                        } else {
                            onClick()
                        }
                    },
                )
                .border(XinghouTokens.Hairline, XinghouTokens.GlassStroke, cardShape)
                .semantics {
                    role = Role.Button
                    contentDescription = "$label ${body.condition} ${TemperatureFormatter.formatBody(body, unit)}"
                },
        ) {
            LegacyHeroScene(
                body = body,
                phase = 0.32f,
                modifier = Modifier.matchParentSize(),
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            0f to Color.Black.copy(alpha = 0.46f),
                            0.55f to Color.Black.copy(alpha = 0.22f),
                            1f to Color.Black.copy(alpha = 0.34f),
                        ),
                    ),
            )
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = XinghouTokens.Space16, vertical = XinghouTokens.Space14),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = label,
                        color = Color.White,
                        fontSize = labelSp.sp,
                        lineHeight = (labelSp * 1.25f).sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(XinghouTokens.Space4))
                    Text(
                        text = body.condition,
                        color = Color.White.copy(alpha = 0.86f),
                        fontSize = conditionSp.sp,
                        lineHeight = (conditionSp * 1.25f).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!isSaved) {
                        Spacer(Modifier.height(XinghouTokens.Space2))
                        Text(
                            text = "点击添加",
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = XinghouType.Micro,
                            lineHeight = XinghouLineHeight.Micro,
                        )
                    }
                }
                Spacer(Modifier.width(XinghouTokens.Space8))
                Column(
                    modifier = Modifier.widthIn(min = XinghouTokens.Space64, max = if (compact) XinghouTokens.Space84 else XinghouTokens.ManageTempWidth),
                    horizontalAlignment = Alignment.End,
                ) {
                    val tempText = TemperatureFormatter.formatBody(body, unit, compact = true)
                    val tempSp = autoFitSp(tempText, if (compact) 84.dp else 92.dp, XinghouType.ManageTemp.value, 13f)
                    Text(
                        text = tempText,
                        color = Color.White,
                        fontSize = tempSp.sp,
                        lineHeight = (tempSp * 1.15f).sp,
                        fontWeight = FontWeight.Light,
                        style = TabularNumbers,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(XinghouTokens.Space3))
                    val rangeText = "${TemperatureFormatter.formatBodyHigh(body, unit, compact = true)} / ${TemperatureFormatter.formatBodyLow(body, unit, compact = true)}"
                    val rangeSp = autoFitSp(rangeText, if (compact) 84.dp else 92.dp, XinghouType.ManageRange.value, 4f)
                    Text(
                        text = rangeText,
                        color = Color.White.copy(alpha = 0.82f),
                        fontSize = rangeSp.sp,
                        lineHeight = (rangeSp * 1.25f).sp,
                        style = TabularNumbers,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun DestinationPill(
    label: String,
    isSaved: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val labelSp = autoFitSp(label, 108.dp, XinghouType.AddPill.value, 7f)
    val shape = RoundedCornerShape(XinghouTokens.PillCorner)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = XinghouTokens.AddPillHeight)
            .pressScale(interaction, pressedScale = if (enabled) 0.95f else 1f)
            .clip(shape)
            .background(if (isSaved) XinghouTokens.PillSavedFill else XinghouTokens.GlassFill)
            .then(
                if (isSaved) Modifier.border(XinghouTokens.Hairline, XinghouTokens.PillSavedStroke, shape) else Modifier,
            )
            .clickable(enabled = enabled, interactionSource = interaction, indication = null, onClick = onClick)
            .semantics {
                role = Role.Button
                contentDescription = if (isSaved) "$label 已添加" else label
            }
            .padding(horizontal = XinghouTokens.Space12),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (enabled) XinghouTokens.TextPrimary else XinghouTokens.TextTertiary,
            fontSize = labelSp.sp,
            lineHeight = (labelSp * 1.25f).sp,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(XinghouTokens.SearchHeight)
            .clip(RoundedCornerShape(XinghouTokens.SearchCorner))
            .background(XinghouTokens.SearchFillMuted),
        contentAlignment = Alignment.CenterStart,
    ) {
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = TextStyle(
                color = XinghouTokens.TextPrimary,
                fontSize = XinghouType.Body,
                lineHeight = XinghouLineHeight.Body,
            ),
            cursorBrush = SolidColor(XinghouTokens.AccentYellow),
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = XinghouTokens.Space40, end = if (query.isEmpty()) XinghouTokens.Space16 else XinghouTokens.Space40),
            decorationBox = { inner ->
                Box(modifier = Modifier.fillMaxWidth()) {
                    if (query.isEmpty()) {
                        Text(
                            "搜索目的地",
                            color = XinghouTokens.TextTertiary,
                            fontSize = XinghouType.Body,
                            lineHeight = XinghouLineHeight.Body,
                        )
                    }
                    inner()
                }
            },
        )
        SearchGlyph(modifier = Modifier.padding(start = XinghouTokens.Space14))
        if (query.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = XinghouTokens.Space12)
                    .size(XinghouTokens.Space24)
                    .clip(CircleShape)
                    .clickable { onQueryChange("") }
                    .semantics { contentDescription = "清除搜索" },
                contentAlignment = Alignment.Center,
            ) { ClearGlyph() }
        }
    }
}

@Composable
private fun SearchGlyph(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(XinghouTokens.Space16)) {
        val stroke = XinghouTokens.GlyphStrokeBold.toPx()
        drawCircle(
            color = XinghouTokens.TextSecondary,
            radius = size.minDimension * 0.32f,
            center = Offset(size.width * 0.43f, size.height * 0.43f),
            style = Stroke(width = stroke),
        )
        drawLine(
            color = XinghouTokens.TextSecondary,
            start = Offset(size.width * 0.66f, size.height * 0.66f),
            end = Offset(size.width * 0.90f, size.height * 0.90f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun ClearGlyph() {
    Canvas(modifier = Modifier.size(XinghouTokens.Space10)) {
        val stroke = XinghouTokens.GlyphStrokeBold.toPx()
        drawLine(XinghouTokens.TextPrimary, Offset(0f, 0f), Offset(size.width, size.height), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(XinghouTokens.TextPrimary, Offset(size.width, 0f), Offset(0f, size.height), strokeWidth = stroke, cap = StrokeCap.Round)
    }
}

@Composable
private fun CircleIconButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(XinghouTokens.IconButtonSize)
            .pressScale(interaction, pressedScale = 0.90f)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.10f))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .semantics {
                role = Role.Button
                contentDescription = label
            },
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun CloseGlyph() {
    Canvas(modifier = Modifier.size(XinghouTokens.Space14)) {
        drawLine(
            XinghouTokens.TextPrimary,
            Offset(0f, 0f),
            Offset(size.width, size.height),
            strokeWidth = XinghouTokens.GlyphStrokeBold.toPx(),
            cap = StrokeCap.Round,
        )
        drawLine(
            XinghouTokens.TextPrimary,
            Offset(size.width, 0f),
            Offset(0f, size.height),
            strokeWidth = XinghouTokens.GlyphStrokeBold.toPx(),
            cap = StrokeCap.Round,
        )
    }
}
