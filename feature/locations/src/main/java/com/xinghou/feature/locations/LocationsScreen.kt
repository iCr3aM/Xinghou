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
import androidx.compose.ui.platform.LocalDensity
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
import com.xinghou.core.designsystem.component.fitSp
import com.xinghou.core.designsystem.component.pressScale
import com.xinghou.core.designsystem.theme.TabularNumbers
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
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    val tempSp = remember(savedBodies, unit, fontScale) {
        savedBodies.minOfOrNull { fitSp(TemperatureFormatter.format(it.temperatureC, unit), 96f, 30f, 12f, fontScale) }
            ?: 30f
    }
    val rangeSp = remember(savedBodies, unit, fontScale) {
        savedBodies.minOfOrNull {
            val text = "${TemperatureFormatter.format(it.highC, unit)} / ${TemperatureFormatter.format(it.lowC, unit)}"
            fitSp(text, 96f, 12f, 8f, fontScale)
        } ?: 12f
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
                .height(54.dp)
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
                fontSize = 20.sp,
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
                                fontSize = 14.sp,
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
                                fontSize = 14.sp,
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
            modifier = Modifier.padding(start = XinghouTokens.PageHorizontalPadding, top = 14.dp, bottom = 6.dp),
        )
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(
                start = XinghouTokens.PageHorizontalPadding,
                end = XinghouTokens.PageHorizontalPadding,
                top = 4.dp,
                bottom = 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(filtered, key = { it.id }) { body ->
                ManagedDestinationCard(
                    body = body,
                    label = destinationLabel(body, duplicateNames),
                    unit = unit,
                    tempSp = tempSp,
                    rangeSp = rangeSp,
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
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                    )
                }
            }
        }
    }
}

/** 添加目的地页：顶部搜索胶囊 + 右侧 X，3 列胶囊网格，已添加带浅色描边。 */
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
                .height(54.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.10f)),
                contentAlignment = Alignment.CenterStart,
            ) {
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = TextStyle(color = XinghouTokens.TextPrimary, fontSize = 14.sp),
                    cursorBrush = SolidColor(XinghouTokens.AccentYellow),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .padding(horizontal = 18.dp),
                    decorationBox = { inner ->
                        if (query.isEmpty()) {
                            Text("搜索目的地", color = XinghouTokens.TextTertiary, fontSize = 14.sp)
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
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(start = XinghouTokens.PageHorizontalPadding, top = 12.dp, bottom = 8.dp),
        )
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(
                start = XinghouTokens.PageHorizontalPadding,
                end = XinghouTokens.PageHorizontalPadding,
                top = 4.dp,
                bottom = 24.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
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
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                    )
                }
            }
        }
    }
}

private fun matchesQuery(body: CelestialBody, query: String): Boolean =
    listOf(body.nameZh, body.nameEn, body.locationName, body.condition, body.parentNameZh)
        .any { it.contains(query, ignoreCase = true) }

private fun duplicateNameSet(bodies: List<CelestialBody>): Set<String> =
    bodies.groupingBy { it.nameZh }.eachCount().filter { it.value > 1 }.keys

/** 名称唯一时用短名，重名时用「父天体 + 名称」避免歧义。 */
private fun destinationLabel(body: CelestialBody, duplicateNames: Set<String>): String =
    if (body.nameZh in duplicateNames) body.displayTitle else body.nameZh

@Composable
private fun ManagedDestinationCard(
    body: CelestialBody,
    label: String,
    unit: TemperatureUnit,
    tempSp: Float,
    rangeSp: Float,
    editMode: Boolean,
    canRemove: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit,
) {
    val palette = remember(body.condition, body.scene) { heroPalette(body) }
    val cardInteraction = remember { MutableInteractionSource() }
    val cardShape = RoundedCornerShape(XinghouTokens.CardCorner)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(112.dp)
            .pressScale(cardInteraction, pressedScale = if (editMode) 1f else 0.97f)
            .clip(cardShape)
            .background(Brush.linearGradient(listOf(palette.top, palette.mid, palette.bottom)))
            .background(Color(0x1F000000))
            .border(1.dp, Color.White.copy(alpha = 0.14f), cardShape)
            .clickable(
                interactionSource = cardInteraction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (editMode) {
            val removeInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .pressScale(removeInteraction, pressedScale = 0.88f)
                    .clip(CircleShape)
                    .background(
                        if (canRemove) Color(0xCCD9534F) else Color.White.copy(alpha = 0.12f),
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
                Canvas(modifier = Modifier.size(12.dp)) {
                    drawLine(
                        Color.White,
                        Offset(0f, size.height / 2),
                        Offset(size.width, size.height / 2),
                        strokeWidth = 1.8.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                color = XinghouTokens.TextPrimary,
                fontSize = XinghouType.CardTitle,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(5.dp))
            Text(
                text = body.condition,
                color = palette.textSecondary,
                fontSize = XinghouType.Secondary,
                lineHeight = 16.sp,
                maxLines = 1,
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(
            modifier = Modifier.width(96.dp),
            horizontalAlignment = Alignment.End,
        ) {
            val tempText = TemperatureFormatter.format(body.temperatureC, unit)
            Text(
                text = tempText,
                color = XinghouTokens.TextPrimary,
                fontSize = tempSp.sp,
                lineHeight = (tempSp * 1.12f).sp,
                fontWeight = FontWeight.Light,
                style = TabularNumbers,
                maxLines = 1,
            )
            Spacer(Modifier.height(4.dp))
            val rangeText = "${TemperatureFormatter.format(body.highC, unit)} / ${TemperatureFormatter.format(body.lowC, unit)}"
            Text(
                text = rangeText,
                color = palette.textSecondary,
                fontSize = rangeSp.sp,
                lineHeight = (rangeSp * 1.25f).sp,
                style = TabularNumbers,
                maxLines = 1,
            )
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
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .pressScale(interaction, pressedScale = 0.95f)
            .clip(shape)
            .background(Color.White.copy(alpha = if (isSaved) 0.18f else 0.08f))
            .then(
                if (isSaved) Modifier.border(1.dp, Color.White.copy(alpha = 0.55f), shape) else Modifier,
            )
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = XinghouTokens.TextPrimary,
            fontSize = XinghouType.Body,
            lineHeight = 18.sp,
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
            .height(46.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.09f)),
        contentAlignment = Alignment.CenterStart,
    ) {
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = TextStyle(color = XinghouTokens.TextPrimary, fontSize = 14.sp),
            cursorBrush = SolidColor(XinghouTokens.AccentYellow),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            decorationBox = { inner ->
                if (query.isEmpty()) {
                    Text("搜索目的地", color = XinghouTokens.TextTertiary, fontSize = 14.sp)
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
            .size(36.dp)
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
    Canvas(modifier = Modifier.size(14.dp)) {
        drawLine(
            XinghouTokens.TextPrimary,
            Offset(0f, 0f),
            Offset(size.width, size.height),
            strokeWidth = 1.7.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawLine(
            XinghouTokens.TextPrimary,
            Offset(size.width, 0f),
            Offset(0f, size.height),
            strokeWidth = 1.7.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun MoreGlyph() {
    Canvas(modifier = Modifier.size(width = 6.dp, height = 18.dp)) {
        val radius = 1.6.dp.toPx()
        listOf(0.16f, 0.5f, 0.84f).forEach { y ->
            drawCircle(
                color = XinghouTokens.TextPrimary,
                radius = radius,
                center = Offset(size.width / 2f, size.height * y),
            )
        }
    }
}
