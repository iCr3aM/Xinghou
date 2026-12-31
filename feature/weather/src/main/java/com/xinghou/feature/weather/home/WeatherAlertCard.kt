package com.xinghou.feature.weather.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.xinghou.core.designsystem.component.AlertGlyph
import com.xinghou.core.designsystem.component.XinghouSheet
import com.xinghou.core.designsystem.component.XinghouSheetHeader
import com.xinghou.core.designsystem.component.XinghouText
import com.xinghou.core.designsystem.component.rememberHorizontalOverscrollConnection
import com.xinghou.core.designsystem.component.xinghouClickable
import com.xinghou.core.designsystem.theme.tokens.AdaptiveTextTokens
import com.xinghou.core.designsystem.theme.tokens.AlertTokens
import com.xinghou.core.designsystem.theme.tokens.ComponentTokens
import com.xinghou.core.designsystem.theme.tokens.LayoutTokens
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.designsystem.theme.tokens.ShapeTokens
import com.xinghou.core.designsystem.theme.tokens.XinghouTypeScale
import com.xinghou.core.domain.alerts.alertLabelKind
import com.xinghou.core.domain.alerts.alertLabelText
import com.xinghou.core.domain.alerts.alertMetaParts
import com.xinghou.core.domain.alerts.orderedAlertIdsForDetail
import com.xinghou.core.model.WeatherAlert

/** 预警条：无圆角容器，以左侧严重度色条 + 柔和底色区分；四段式纵向层级。 */
@Composable
internal fun WeatherAlertCard(
    alert: WeatherAlert,
    nowMillis: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    fillHeight: Boolean = false,
) {
    val colors = LocalXinghouColors.current
    val severityColor = AlertTokens.colorFor(alert.severity, colors)
    val container = AlertTokens.containerFor(alert.severity, colors)
    val sizeModifier = if (fillHeight) {
        Modifier.fillMaxWidth().fillMaxHeight()
    } else {
        Modifier.fillMaxWidth().height(IntrinsicSize.Min)
    }
    Row(
        modifier = modifier
            .then(sizeModifier)
            .background(container)
            .then(
                if (highlighted) {
                    Modifier.border(1.dp, colors.accent.copy(alpha = 0.85f))
                } else {
                    Modifier
                },
            )
            .xinghouClickable(
                onClick = onClick,
                pressedScale = 0.98f,
            )
            .semantics(mergeDescendants = true) { },
    ) {
        Box(
            modifier = Modifier
                .width(ComponentTokens.Alert.severityBarWidth)
                .fillMaxHeight()
                .background(severityColor),
        )
        AlertContent(
            alert = alert,
            nowMillis = nowMillis,
            modifier = Modifier
                .weight(1f)
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
        )
    }
}

@Composable
private fun AlertContent(
    alert: WeatherAlert,
    nowMillis: Long,
    hideLabel: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val colors = LocalXinghouColors.current
    val labelKind = alertLabelKind(alert)
    val meta = alertMetaParts(alert, nowMillis).joinToString(" / ")
    Column(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AlertGlyph(
                kind = alert.kind,
                category = alert.category,
                severity = alert.severity,
                persistent = alert.persistent,
            )
            if (!hideLabel) {
                XinghouText(
                    text = alertLabelText(labelKind),
                    role = AdaptiveTextTokens.RowMeta,
                    color = colors.inkSecondary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        XinghouText(
            text = alert.title,
            role = AdaptiveTextTokens.ItemTitle,
            color = colors.inkPrimary,
            fontWeight = FontWeight.SemiBold,
            maxLines = 3,
        )
        if (meta.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            XinghouText(
                text = meta,
                role = AdaptiveTextTokens.Caption,
                color = colors.inkSecondary,
                maxLines = 3,
            )
        }
        Spacer(Modifier.height(8.dp))
        XinghouText(
            text = alert.body,
            role = AdaptiveTextTokens.Condition,
            color = colors.inkSecondary,
            maxLines = 6,
        )
        alert.action?.takeIf { it.isNotBlank() }?.let { action ->
            Spacer(Modifier.height(8.dp))
            XinghouText(
                text = action,
                role = AdaptiveTextTokens.Condition,
                color = colors.inkPrimary,
                fontWeight = FontWeight.SemiBold,
                maxLines = 4,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AlertCarousel(
    alerts: List<WeatherAlert>,
    nowMillis: Long,
    onAlertClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (alerts.isEmpty()) return
    if (alerts.size == 1) {
        WeatherAlertCard(
            alert = alerts.first(),
            nowMillis = nowMillis,
            onClick = { onAlertClick(0) },
            modifier = modifier.fillMaxWidth(),
        )
        return
    }
    val colors = LocalXinghouColors.current
    val pagerState = rememberPagerState(pageCount = { alerts.size })
    val overscrollConnection = rememberHorizontalOverscrollConnection()
    val density = LocalDensity.current
    SubcomposeLayout(modifier = modifier.fillMaxWidth()) { constraints ->
        val width = constraints.maxWidth
        val measureConstraints = Constraints(minWidth = width, maxWidth = width)
        // 先以相同宽度测量全部卡片内容，取最大高度作为统一卡高，避免各卡随正文行数高低不一。
        val measured = alerts.mapIndexed { index, alert ->
            subcompose("measure_$index") {
                WeatherAlertCard(
                    alert = alert,
                    nowMillis = nowMillis,
                    onClick = {},
                    modifier = Modifier.fillMaxWidth(),
                )
            }.map { it.measure(measureConstraints) }
        }
        val cardHeight = measured.maxOfOrNull { list -> list.maxOfOrNull { it.height } ?: 0 } ?: 0
        val cardHeightDp = with(density) { cardHeight.toDp() }
        val content = subcompose("carousel") {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalPager(
                    state = pagerState,
                    pageSize = PageSize.Fill,
                    pageSpacing = 12.dp,
                    beyondViewportPageCount = 1,
                    userScrollEnabled = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(cardHeightDp)
                        .nestedScroll(overscrollConnection)
                        .testTag("alert_carousel"),
                ) { page ->
                    val alert = alerts[page]
                    WeatherAlertCard(
                        alert = alert,
                        nowMillis = nowMillis,
                        onClick = { onAlertClick(page) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight()
                            .testTag("alert_card_${alert.id}")
                            .semantics { stateDescription = "第 ${page + 1} 条，共 ${alerts.size} 条" },
                        fillHeight = true,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(alerts.size) { index ->
                        // pager 偏移只在 draw 阶段读取：轮播拖动期间指示点不再逐帧重组/重测
                        //（旧实现在 SubcomposeLayout 组合体内读 currentPageOffsetFraction）。
                        // 槽位宽度固定，胶囊在槽内按邻近度伸缩，布局稳定无回流抖动。
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 2.dp)
                                .height(4.dp)
                                .width(18.dp)
                                .drawBehind {
                                    val position = pagerState.currentPage + pagerState.currentPageOffsetFraction
                                    val proximity = (1f - kotlin.math.abs(position - index)).coerceIn(0f, 1f)
                                    val dotWidth = 6.dp.toPx() + 12.dp.toPx() * proximity
                                    drawRoundRect(
                                        color = lerp(colors.inkTertiary.copy(alpha = 0.5f), colors.accentFunctional, proximity),
                                        topLeft = Offset(center.x - dotWidth / 2f, center.y),
                                        size = Size(dotWidth, size.height),
                                        cornerRadius = CornerRadius(size.height / 2f),
                                    )
                                },
                        )
                    }
                }
            }
        }.map { it.measure(constraints) }
        val totalHeight = content.maxOfOrNull { it.height } ?: 0
        layout(width, totalHeight) {
            content.forEach { it.place(0, 0) }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AlertDetailSheet(
    alerts: List<WeatherAlert>,
    initialIndex: Int?,
    nowMillis: Long,
    onDismiss: () -> Unit,
) {
    val colors = LocalXinghouColors.current
    val orderedIds = remember(alerts) { orderedAlertIdsForDetail(alerts) }
    val ordered = remember(alerts, orderedIds) {
        val byId = alerts.associateBy { it.id }
        orderedIds.mapNotNull { byId[it] }
    }
    val active = remember(ordered) { ordered.filterNot { it.persistent } }
    val environment = remember(ordered) { ordered.filter { it.persistent } }
    val targetId = initialIndex?.let { alerts.getOrNull(it)?.id }
    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(targetId, ordered) {
        if (targetId != null) requester.bringIntoView()
    }
    XinghouSheet(
        onDismissRequest = onDismiss,
        heightFraction = 0.90f,
        fillHeight = false,
    ) { dismiss ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
            XinghouSheetHeader(
                title = "预警提示",
                onClose = dismiss,
                closeDescription = "关闭预警提示",
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = LayoutTokens.pageHorizontalPadding),
            ) {
                if (active.isNotEmpty()) {
                    AlertGroup(
                        title = "预警与风险",
                        alerts = active,
                        nowMillis = nowMillis,
                        targetId = targetId,
                        requester = requester,
                    )
                }
                if (environment.isNotEmpty()) {
                    if (active.isNotEmpty()) Spacer(Modifier.height(16.dp))
                    AlertGroup(
                        title = "环境提示",
                        alerts = environment,
                        nowMillis = nowMillis,
                        targetId = targetId,
                        requester = requester,
                        hideLabel = true,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlertGroup(
    title: String,
    alerts: List<WeatherAlert>,
    nowMillis: Long,
    targetId: String?,
    requester: BringIntoViewRequester,
    hideLabel: Boolean = false,
) {
    val colors = LocalXinghouColors.current
    Text(
        text = title,
        color = colors.inkSecondary,
        style = XinghouTypeScale.Kicker,
    )
    Spacer(Modifier.height(8.dp))
    alerts.forEachIndexed { index, alert ->
        val highlighted = alert.id == targetId
        AlertDetailItem(
            alert = alert,
            nowMillis = nowMillis,
            highlighted = highlighted,
            hideLabel = hideLabel,
            modifier = Modifier
                .fillMaxWidth()
                .then(if (highlighted) Modifier.testTag("alert_detail_highlighted") else Modifier)
                .then(if (highlighted) Modifier.bringIntoViewRequester(requester) else Modifier),
        )
        if (index != alerts.lastIndex) Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun AlertDetailItem(
    alert: WeatherAlert,
    nowMillis: Long,
    highlighted: Boolean,
    hideLabel: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val colors = LocalXinghouColors.current
    val severityColor = AlertTokens.colorFor(alert.severity, colors)
    val container = AlertTokens.containerFor(alert.severity, colors)
    Row(
        modifier = modifier
            .height(IntrinsicSize.Min)
            .background(container)
            .then(
                if (highlighted) {
                    Modifier.border(1.dp, colors.accent.copy(alpha = 0.85f))
                } else {
                    Modifier
                },
            ),
    ) {
        Box(
            modifier = Modifier
                .width(ComponentTokens.Alert.severityBarWidth)
                .fillMaxHeight()
                .background(severityColor),
        )
        AlertContent(
            alert = alert,
            nowMillis = nowMillis,
            hideLabel = hideLabel,
            modifier = Modifier
                .weight(1f)
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
        )
    }
}
