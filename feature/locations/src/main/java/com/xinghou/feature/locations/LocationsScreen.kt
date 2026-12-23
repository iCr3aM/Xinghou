package com.xinghou.feature.locations

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xinghou.core.designsystem.component.pressScale
import com.xinghou.core.designsystem.scene.HeroScene
import com.xinghou.core.designsystem.theme.TabularNumbers
import com.xinghou.core.designsystem.theme.XinghouLineHeight
import com.xinghou.core.designsystem.theme.XinghouTokens
import com.xinghou.core.designsystem.theme.XinghouType
import com.xinghou.core.designsystem.theme.heroPalette
import com.xinghou.core.domain.TemperatureFormatter
import com.xinghou.core.domain.destinations.FeaturedDestinations
import com.xinghou.core.domain.repository.SettingsRepository
import com.xinghou.core.domain.repository.WeatherRepository
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.TemperatureUnit
import kotlinx.coroutines.launch

/** 目的地管理页：左上 X、居中标题、右上 ⋮ 菜单（编辑/完成、恢复默认列表）。 */
@Composable
fun LocationsRoute(
    weatherRepository: WeatherRepository,
    settingsRepository: SettingsRepository,
    onBack: () -> Unit,
    onSelected: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bodies by weatherRepository.observeBodies()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val selected by weatherRepository.observeSelectedBody()
        .collectAsStateWithLifecycle(initialValue = null)
    val savedIds by weatherRepository.observeSavedBodyIds()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val unit by settingsRepository.observeTemperatureUnit()
        .collectAsStateWithLifecycle(initialValue = TemperatureUnit.CELSIUS)
    var query by remember { mutableStateOf("") }
    var editMode by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val palette = selected?.let { heroPalette(it) }
    val duplicateNames = remember(bodies) { duplicateNameSet(bodies) }
    val savedBodies = remember(bodies, savedIds) {
        val byId = bodies.associateBy { it.id }
        savedIds.mapNotNull { id -> byId[id] }
    }
    val filtered = remember(savedBodies, query) {
        val q = query.trim()
        if (q.isEmpty()) savedBodies else savedBodies.filter { matchesQuery(it, q) }
    }
    val background = remember(palette) {
        if (palette == null) {
            Brush.verticalGradient(listOf(XinghouTokens.ContentTop, XinghouTokens.ContentBottom))
        } else {
            Brush.verticalGradient(listOf(palette.contentTop, palette.contentMid, palette.contentBottom))
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(XinghouTokens.TopBarHeight)
                .padding(horizontal = XinghouTokens.PageHorizontalPadding),
        ) {
            CircleIconButton(
                label = "关闭",
                onClick = onBack,
                modifier = Modifier.align(Alignment.CenterStart),
            ) { CloseGlyph() }
            Text(
                text = "目的地管理",
                color = XinghouTokens.TextPrimary,
                fontSize = XinghouType.PageTitle,
                lineHeight = XinghouLineHeight.PageTitle,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.align(Alignment.Center),
            )
            Box(modifier = Modifier.align(Alignment.CenterEnd)) {
                CircleIconButton(
                    label = "更多操作",
                    onClick = { menuExpanded = true },
                ) { MoreGlyph() }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = if (editMode) "完成" else "编辑",
                                color = XinghouTokens.TextPrimary,
                                fontSize = XinghouType.Body,
                                lineHeight = XinghouLineHeight.Body,
                            )
                        },
                        onClick = {
                            editMode = !editMode
                            menuExpanded = false
                        },
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "恢复默认列表",
                                color = XinghouTokens.TextPrimary,
                                fontSize = XinghouType.Body,
                                lineHeight = XinghouLineHeight.Body,
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            editMode = false
                            query = ""
                            scope.launch { weatherRepository.resetSavedBodies() }
                        },
                    )
                }
            }
        }
        SearchField(
            query = query,
            onQueryChange = { query = it },
            modifier = Modifier.padding(horizontal = XinghouTokens.PageHorizontalPadding),
        )
        Text(
            text = "已添加目的地",
            color = palette?.textSecondary ?: XinghouTokens.TextSecondary,
            fontSize = XinghouType.Compact,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(start = XinghouTokens.PageHorizontalPadding, top = XinghouTokens.Space14, bottom = XinghouTokens.Space6),
        )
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
                ManagedDestinationCard(
                    body = body,
                    label = destinationLabel(body, duplicateNames),
                    unit = unit,
                    editMode = editMode,
                    canRemove = savedIds.size > 1,
                    onClick = {
                        if (!editMode) {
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
            if (filtered.isEmpty()) {
                item(key = "empty") {
                    Text(
                        text = "没有匹配的目的地",
                        color = XinghouTokens.TextSecondary,
                        fontSize = XinghouType.Body,
                        lineHeight = XinghouLineHeight.Body,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = XinghouTokens.Space32),
                    )
                }
            }
        }
    }
}

/** 添加目的地页：顶部搜索胶囊 + 右侧 X，推荐目的地 2 列胶囊，已添加带浅色描边。 */
@Composable
fun AddLocationsRoute(
    weatherRepository: WeatherRepository,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val allBodies by weatherRepository.observeBodies()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val savedIds by weatherRepository.observeSavedBodyIds()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    var query by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        keyboard?.show()
    }

    val featuredBodies = remember(allBodies) { FeaturedDestinations.order(allBodies) }
    val duplicateNames = remember(featuredBodies) { duplicateNameSet(featuredBodies) }
    val filtered = remember(featuredBodies, query) {
        val q = query.trim()
        if (q.isEmpty()) featuredBodies else featuredBodies.filter { matchesQuery(it, q) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(XinghouTokens.ContentTop, XinghouTokens.ContentBottom)),
            )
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
                    onValueChange = { query = it },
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
                        .padding(horizontal = XinghouTokens.Space18),
                    decorationBox = { inner ->
                        if (query.isEmpty()) {
                            Text(
                                "搜索目的地",
                                color = XinghouTokens.TextTertiary,
                                fontSize = XinghouType.Body,
                                lineHeight = XinghouLineHeight.Body,
                            )
                        }
                        inner()
                    },
                )
            }
            CircleIconButton(label = "关闭", onClick = onBack) { CloseGlyph() }
        }
        Text(
            text = "推荐目的地",
            color = XinghouTokens.TextSecondary,
            fontSize = XinghouType.Compact,
            lineHeight = XinghouLineHeight.Compact,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(start = XinghouTokens.PageHorizontalPadding, top = XinghouTokens.Space12, bottom = XinghouTokens.Space8),
        )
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
                DestinationPill(
                    label = destinationLabel(body, duplicateNames),
                    isSaved = body.id in savedIds,
                    onClick = {
                        scope.launch {
                            if (body.id !in savedIds) {
                                weatherRepository.addSavedBody(body.id)
                            }
                            weatherRepository.selectBody(body.id)
                            onBack()
                        }
                    },
                )
            }
            if (filtered.isEmpty()) {
                item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        text = "没有匹配的目的地",
                        color = XinghouTokens.TextSecondary,
                        fontSize = XinghouType.Body,
                        lineHeight = XinghouLineHeight.Body,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = XinghouTokens.Space32),
                    )
                }
            }
        }
    }
}

private fun matchesQuery(body: CelestialBody, query: String): Boolean =
    listOf(body.nameZh, body.cleanNameZh, body.nameEn, body.locationName, body.condition, body.parentNameZh)
        .any { it.contains(query, ignoreCase = true) }

private fun duplicateNameSet(bodies: List<CelestialBody>): Set<String> =
    bodies.groupingBy { it.cleanNameZh }.eachCount().filter { it.value > 1 }.keys

/** 名称唯一时用短名，重名时用「父天体 + 名称」；过长名称优先在空格处换行。 */
private fun destinationLabel(body: CelestialBody, duplicateNames: Set<String>): String {
    val raw = if (body.cleanNameZh in duplicateNames) body.displayTitle else body.cleanNameZh
    return if (raw.length > 10 && raw.contains(" ")) raw.replaceFirst(" ", "\n") else raw
}

@Composable
private fun ManagedDestinationCard(
    body: CelestialBody,
    label: String,
    unit: TemperatureUnit,
    editMode: Boolean,
    canRemove: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit,
) {
    val palette = remember(body.condition, body.scene) { heroPalette(body) }
    val cardInteraction = remember { MutableInteractionSource() }
    val cardShape = RoundedCornerShape(XinghouTokens.CardCorner)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(XinghouTokens.ManageCardHeight)
            .pressScale(cardInteraction, pressedScale = if (editMode) 1f else 0.97f)
            .clip(cardShape)
            .background(XinghouTokens.ManageCardBackdrop)
            .border(XinghouTokens.Hairline, XinghouTokens.ManageCardStroke, cardShape)
            .clickable(
                interactionSource = cardInteraction,
                indication = null,
                onClick = onClick,
            ),
    ) {
        // 左 1/3 场景条（固定 4:3），右 2/3 文字；避免全屏 shader 被压成一条。
        Row(
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .width(XinghouTokens.ManageSceneWidth)
                    .fillMaxHeight()
                    .background(
                        Brush.verticalGradient(
                            listOf(palette.top, palette.mid, palette.bottom),
                        ),
                    ),
            ) {
                HeroScene(
                    body = body,
                    phase = 0.32f,
                    modifier = Modifier.matchParentSize(),
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    XinghouTokens.SceneCardScrimTop,
                                    Color.Transparent,
                                    XinghouTokens.SceneCardScrimBottom,
                                ),
                            ),
                        ),
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(horizontal = XinghouTokens.CardInnerPadding, vertical = XinghouTokens.Space14),
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (editMode) {
                        val removeInteraction = remember { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .size(XinghouTokens.Space32)
                                .pressScale(removeInteraction, pressedScale = 0.88f)
                                .clip(CircleShape)
                                .background(
                                    if (canRemove) XinghouTokens.RemoveFill else XinghouTokens.RemoveDisabled,
                                )
                                .clickable(
                                    enabled = canRemove,
                                    interactionSource = removeInteraction,
                                    indication = null,
                                    onClick = onRemove,
                                )
                                .semantics { contentDescription = "移除 $label" },
                            contentAlignment = Alignment.Center,
                        ) {
                            Canvas(modifier = Modifier.size(XinghouTokens.Space12)) {
                                drawLine(
                                    Color.White,
                                    Offset(0f, size.height / 2),
                                    Offset(size.width, size.height / 2),
                                    strokeWidth = XinghouTokens.GlyphStrokeHeavy.toPx(),
                                    cap = StrokeCap.Round,
                                )
                            }
                        }
                        Spacer(Modifier.width(XinghouTokens.Space12))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = label,
                            color = XinghouTokens.TextPrimary,
                            fontSize = XinghouType.CardTitle,
                            lineHeight = XinghouLineHeight.CardTitle,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(XinghouTokens.Space5))
                        Text(
                            text = body.condition,
                            color = palette.textSecondary,
                            fontSize = XinghouType.Secondary,
                            lineHeight = XinghouLineHeight.Secondary,
                            maxLines = 1,
                        )
                    }
                    Spacer(Modifier.width(XinghouTokens.Space8))
                    Column(
                        modifier = Modifier.width(XinghouTokens.ManageTempWidth),
                        horizontalAlignment = Alignment.End,
                    ) {
                        val tempText = TemperatureFormatter.formatCompact(body.temperatureC, unit)
                        Text(
                            text = tempText,
                            color = XinghouTokens.TextPrimary,
                            fontSize = XinghouType.ManageTemp,
                            lineHeight = XinghouLineHeight.DetailValue,
                            fontWeight = FontWeight.Light,
                            style = TabularNumbers,
                            maxLines = 1,
                        )
                        Spacer(Modifier.height(XinghouTokens.Space4))
                        val rangeText = "${TemperatureFormatter.formatCompact(body.highC, unit)} / ${TemperatureFormatter.formatCompact(body.lowC, unit)}"
                        Text(
                            text = rangeText,
                            color = palette.textSecondary,
                            fontSize = XinghouType.ManageRange,
                            lineHeight = XinghouLineHeight.Secondary,
                            style = TabularNumbers,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DestinationPill(
    label: String,
    isSaved: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(XinghouTokens.PillCorner)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(XinghouTokens.AddPillHeight)
            .pressScale(interaction, pressedScale = 0.95f)
            .clip(shape)
            .background(if (isSaved) XinghouTokens.PillSavedFill else XinghouTokens.GlassFill)
            .then(
                if (isSaved) Modifier.border(XinghouTokens.Hairline, XinghouTokens.PillSavedStroke, shape) else Modifier,
            )
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = XinghouTokens.Space12),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = XinghouTokens.TextPrimary,
            fontSize = XinghouType.AddPill,
            lineHeight = XinghouLineHeight.Compact,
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
                .padding(horizontal = XinghouTokens.Space16),
            decorationBox = { inner ->
                if (query.isEmpty()) {
                    Text(
                        "搜索目的地",
                        color = XinghouTokens.TextTertiary,
                        fontSize = XinghouType.Body,
                        lineHeight = XinghouLineHeight.Body,
                    )
                }
                inner()
            },
        )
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
            .semantics { contentDescription = label },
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

@Composable
private fun MoreGlyph() {
    Canvas(modifier = Modifier.size(width = XinghouTokens.Space6, height = XinghouTokens.Space18)) {
        val radius = XinghouTokens.GlyphStrokeBold.toPx()
        listOf(0.16f, 0.5f, 0.84f).forEach { y ->
            drawCircle(
                color = XinghouTokens.TextPrimary,
                radius = radius,
                center = Offset(size.width / 2f, size.height * y),
            )
        }
    }
}
