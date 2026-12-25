package com.xinghou.feature.weather.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.xinghou.core.designsystem.component.AlertGlyph
import com.xinghou.core.designsystem.component.XinghouSheet
import com.xinghou.core.designsystem.component.XinghouSheetHeader
import com.xinghou.core.designsystem.component.XinghouText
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
) {
    val colors = LocalXinghouColors.current
    val severityColor = AlertTokens.colorFor(alert.severity, colors)
    val container = AlertTokens.containerFor(alert.severity, colors)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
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
            XinghouText(
                text = alertLabelText(labelKind),
                role = AdaptiveTextTokens.RowMeta,
                color = colors.inkSecondary,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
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
    val colors = LocalXinghouColors.current
    val pagerState = rememberPagerState(pageCount = { alerts.size })
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val cardWidth = (maxWidth - 48.dp).coerceAtLeast(240.dp).coerceAtMost(maxWidth)
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalPager(
                state = pagerState,
                pageSize = PageSize.Fixed(cardWidth),
                pageSpacing = 12.dp,
                beyondViewportPageCount = 1,
                userScrollEnabled = alerts.size > 1,
                modifier = Modifier.fillMaxWidth().testTag("alert_carousel"),
            ) { page ->
                val alert = alerts[page]
                WeatherAlertCard(
                    alert = alert,
                    nowMillis = nowMillis,
                    onClick = { onAlertClick(page) },
                    modifier = Modifier
                        .width(cardWidth)
                        .testTag("alert_card_${alert.id}")
                        .semantics { stateDescription = "第 ${page + 1} 条，共 ${alerts.size} 条" },
                )
            }
            if (alerts.size > 1) {
                val position = pagerState.currentPage + pagerState.currentPageOffsetFraction
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(alerts.size) { index ->
                        val proximity = (1f - kotlin.math.abs(position - index)).coerceIn(0f, 1f)
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 2.dp)
                                .height(4.dp)
                                .width(6.dp + 12.dp * proximity)
                                .clip(ShapeTokens.Full)
                                .background(lerp(colors.inkTertiary.copy(alpha = 0.5f), colors.accentFunctional, proximity)),
                        )
                    }
                }
            }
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
            modifier = Modifier
                .weight(1f)
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
        )
    }
}
