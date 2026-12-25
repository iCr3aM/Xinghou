package com.xinghou.feature.locations

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xinghou.core.designsystem.component.ObservatoryGlyph
import com.xinghou.core.designsystem.component.ObservatoryIcon
import com.xinghou.core.designsystem.component.SceneThumbnail
import com.xinghou.core.designsystem.component.autoFitSp
import com.xinghou.core.designsystem.component.rememberHaptics
import com.xinghou.core.designsystem.component.xinghouClickable
import com.xinghou.core.designsystem.theme.tokens.ComponentTokens
import com.xinghou.core.designsystem.theme.tokens.LayoutTokens
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.designsystem.theme.tokens.ShapeTokens
import com.xinghou.core.designsystem.theme.tokens.XinghouTypeScale
import com.xinghou.core.designsystem.theme.tokens.xinghouColors
import com.xinghou.core.domain.destinations.DestinationSearch
import com.xinghou.core.domain.destinations.FeaturedDestinations
import com.xinghou.core.domain.destinations.SearchScope
import com.xinghou.core.domain.destinations.SavedDestinations
import com.xinghou.core.domain.repository.SettingsRepository
import com.xinghou.core.domain.repository.WeatherRepository
import com.xinghou.core.domain.theme.SceneThemeResolver
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.TemperatureFormatter
import com.xinghou.core.model.TemperatureUnit
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 目的地管理页：整卡天气缩略背景、搜索全目录、恢复默认确认、左滑露出删除、撤销。 */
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
    var undoBody by remember { mutableStateOf<CelestialBody?>(null) }
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val baseColors = LocalXinghouColors.current
    val selectedScene = remember(selected) { selected?.let { SceneThemeResolver.resolve(it) } }
    val colors = remember(selectedScene) { xinghouColors(selectedScene?.let { Color(it.bodyAccentArgb) }) }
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
    val pageBg = remember(colors, selectedScene) {
        val top = selectedScene?.let { Color(it.skyTopArgb) } ?: baseColors.canvas
        Brush.verticalGradient(listOf(top.copy(alpha = 0.72f), colors.canvas, colors.canvas))
    }

    Box(modifier = modifier.fillMaxSize().background(pageBg)) {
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
                    .padding(horizontal = LayoutTokens.pageHorizontalPadding, vertical = 10.dp),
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
                    val titleSp = autoFitSp("目的地", 120.dp, 24f, 12f)
                    Text(
                        text = "目的地",
                        color = colors.inkPrimary,
                        fontSize = titleSp.sp,
                        lineHeight = (titleSp * 1.2f).sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                    Text(
                        text = "已添加 ${savedIds.size} / ${SavedDestinations.MaxCount}",
                        color = colors.inkSecondary,
                        style = XinghouTypeScale.Caption,
                    )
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
            DestinationSearchField(
                query = query,
                onQueryChange = { query = it; notice = "" },
                modifier = Modifier.padding(horizontal = LayoutTokens.pageHorizontalPadding),
            )
            if (query.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = LayoutTokens.pageHorizontalPadding, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "搜索结果：${filtered.size} 处",
                        color = colors.inkSecondary,
                        style = XinghouTypeScale.Caption,
                    )
                    if (filtered.isEmpty()) {
                        Text(text = "未找到“${query.trim()}”", color = colors.statusWarn, style = XinghouTypeScale.Caption)
                    }
                }
            }
            if (notice.isNotBlank()) {
                Text(
                    text = notice,
                    color = colors.statusWarn,
                    style = XinghouTypeScale.Condition,
                    modifier = Modifier.padding(horizontal = LayoutTokens.pageHorizontalPadding, vertical = 4.dp),
                )
            }
            BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f)) {
                val columns = if (maxWidth >= 540.dp) 2 else 1
                val rows = remember(filtered, columns) { filtered.chunked(columns) }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = LayoutTokens.pageHorizontalPadding,
                        end = LayoutTokens.pageHorizontalPadding,
                        top = 16.dp,
                        bottom = if (undoBody != null) 90.dp else LayoutTokens.cardSpacing,
                    ),
                    verticalArrangement = Arrangement.spacedBy(LayoutTokens.itemGap),
                ) {
                    itemsIndexed(rows, key = { _, row -> row.joinToString(",") { it.id } }) { _, rowBodies ->
                        Row(
                            modifier = Modifier.fillMaxWidth().animateItem(),
                            horizontalArrangement = Arrangement.spacedBy(LayoutTokens.itemGap),
                        ) {
                            rowBodies.forEach { body ->
                                key(body.id) {
                                    val isSaved = body.id in savedSet
                                    ManagedDestinationCard(
                                        body = body,
                                        label = destinationLabel(body, duplicateNames),
                                        unit = unit,
                                        isSelected = body.id == selected?.id,
                                        isSaved = isSaved,
                                        canRemove = isSaved && savedIds.size > 1,
                                        onClick = {
                                            if (!isSaved) {
                                                if (savedIds.size >= SavedDestinations.MaxCount) {
                                                    notice = "最多添加 ${SavedDestinations.MaxCount} 个目的地，请先删除一个"
                                                    haptics.reject()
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
                                        onDelete = {
                                            if (!canRemoveCheck(savedIds.size)) {
                                                notice = "至少保留 1 个目的地"
                                                haptics.reject()
                                            } else {
                                                haptics.confirm()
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
                                            haptics.reject()
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                            repeat(columns - rowBodies.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                    if (filtered.isEmpty()) {
                        item(key = "empty") {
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
        undoBody?.let { removed ->
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 16.dp)
                    .fillMaxWidth()
                    .height(56.dp)
                    .clip(ShapeTokens.PlateInset)
                    .background(colors.control.copy(alpha = 0.94f))
                    .border(1.dp, colors.hairlineStrong, ShapeTokens.PlateInset)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "已移除 ${removed.displayTitle}",
                    color = colors.inkPrimary,
                    style = XinghouTypeScale.Body,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .xinghouClickable(
                            onClick = {
                                val target = removed
                                undoBody = null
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
    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            containerColor = colors.sheet,
            title = { Text("恢复默认列表", color = colors.inkPrimary, style = XinghouTypeScale.CardTitle) },
            text = { Text("将清空自定义列表并恢复 4 个默认目的地，是否继续？", color = colors.inkSecondary, style = XinghouTypeScale.Body) },
            confirmButton = {
                TextButton(onClick = {
                    showResetConfirm = false
                    query = ""
                    scope.launch { weatherRepository.resetSavedBodies() }
                }) { Text("恢复默认", color = colors.accentFunctional) }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("取消", color = colors.inkSecondary) }
            },
        )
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
    onClick: () -> Unit,
    onDelete: () -> Unit,
    onCannotRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalXinghouColors.current
    val density = LocalDensity.current
    val revealWidth = ComponentTokens.Manage.swipeRevealWidth
    val revealPx = with(density) { revealWidth.toPx() }
    var reveal by remember(body.id) { mutableFloatStateOf(0f) }
    var warned by remember(body.id) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val shape = RoundedCornerShape(ComponentTokens.Manage.corner)
    val fontScale = LocalDensity.current.fontScale
    val cardHeight = ComponentTokens.Manage.cardHeight * fontScale.coerceIn(1f, 1.65f)
    Box(modifier = modifier.height(cardHeight)) {
        // 右侧删除区
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(revealWidth)
                .clip(shape)
                .background(Color(0xCCD9534F))
                .xinghouClickable(onClick = {
                    scope.launch { reveal = 0f }
                    onDelete()
                }, contentDescription = "删除 ${body.displayTitle}"),
            contentAlignment = Alignment.Center,
        ) {
            Text("删除", color = Color.White, style = XinghouTypeScale.Button)
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { translationX = -reveal }
                .pointerInput(body.id, canRemove) {
                    detectHorizontalDragGestures(
                        onDragStart = {
                            reveal = 0f
                            warned = false
                        },
                        onDragEnd = {
                            scope.launch {
                                if (!canRemove) {
                                    reveal = 0f
                                } else if (reveal > revealPx * 0.55f) {
                                    reveal = 0f
                                    onDelete()
                                } else {
                                    reveal = if (reveal > revealPx * 0.3f) revealPx else 0f
                                }
                            }
                        },
                        onHorizontalDrag = { change, amount ->
                            change.consume()
                            if (!canRemove) {
                                reveal = 0f
                                if (isSaved && !warned) {
                                    warned = true
                                    onCannotRemove()
                                }
                            } else {
                                reveal = (reveal - amount).coerceIn(0f, revealPx)
                            }
                        },
                    )
                }
                .clip(shape)
                .border(
                    width = if (isSelected) 1.5.dp else 1.dp,
                    color = if (isSelected) colors.accent.copy(alpha = 0.55f) else colors.hairlineStrong,
                    shape = shape,
                )
                .xinghouClickable(
                    onClick = {
                        if (reveal > 1f) reveal = 0f else onClick()
                    },
                    pressedScale = 0.98f,
                    contentDescription = "${body.displayTitle}，${body.condition}",
                ),
        ) {
            SceneThumbnail(
                body = body,
                modifier = Modifier.matchParentSize(),
                fallbackColors = {
                    listOf(Color(body.scene.topColor), Color(body.scene.midColor), Color(body.scene.bottomColor))
                },
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.42f),
                                Color.Black.copy(alpha = 0.18f),
                                Color.Black.copy(alpha = 0.58f),
                            ),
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
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val titleWidth = (LocalConfiguration.current.screenWidthDp.dp -
                        LayoutTokens.pageHorizontalPadding * 2 - 32.dp - 120.dp).coerceAtLeast(72.dp)
                    val titleSp = autoFitSp(label, titleWidth * 2f, 16f, 8f)
                    Text(
                        text = label,
                        color = Color.White,
                        fontSize = titleSp.sp,
                        lineHeight = (titleSp * 1.3f).sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = listOf(body.subtitleZh.takeIf { it.isNotBlank() }, body.condition)
                            .filterNotNull().joinToString(" / "),
                        color = Color.White.copy(alpha = 0.86f),
                        style = XinghouTypeScale.Caption,
                        maxLines = 2,
                    )
                }
                val tempText = TemperatureFormatter.formatBody(body, unit)
                val tempSp = autoFitSp(tempText, 88.dp, 26f, 10f)
                Column(
                    modifier = Modifier.widthIn(max = 120.dp),
                    horizontalAlignment = Alignment.End,
                ) {
                    Text(
                        text = tempText,
                        color = Color.White,
                        fontSize = tempSp.sp,
                        lineHeight = (tempSp * 1.05f).sp,
                        fontWeight = FontWeight.Light,
                        maxLines = 1,
                    )
                    val range = "${TemperatureFormatter.formatBodyHigh(body, unit)} / ${TemperatureFormatter.formatBodyLow(body, unit)}"
                    val rangeSp = autoFitSp(range, 112.dp, 12f, 7f)
                    Text(
                        text = range,
                        color = Color.White.copy(alpha = 0.82f),
                        fontSize = rangeSp.sp,
                        lineHeight = (rangeSp * 1.3f).sp,
                        maxLines = 1,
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
                .padding(start = 14.dp)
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
                .padding(start = 44.dp, end = if (query.isEmpty()) 14.dp else 44.dp),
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
    val base = body.displayTitle
    return if (body.cleanNameZh in duplicateNames && body.parentNameZh.isNotBlank() && !base.startsWith(body.parentNameZh)) {
        "${body.parentNameZh} $base"
    } else base
}
