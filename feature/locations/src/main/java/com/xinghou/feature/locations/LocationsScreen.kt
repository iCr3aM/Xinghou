package com.xinghou.feature.locations

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xinghou.core.designsystem.component.GlassCard
import com.xinghou.core.designsystem.component.WeatherGlyph
import com.xinghou.core.designsystem.theme.XinghouTokens
import com.xinghou.core.domain.TemperatureFormatter
import com.xinghou.core.domain.repository.SettingsRepository
import com.xinghou.core.domain.repository.WeatherRepository
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.TemperatureUnit
import kotlinx.coroutines.launch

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
    val unit by settingsRepository.observeTemperatureUnit()
        .collectAsStateWithLifecycle(initialValue = TemperatureUnit.CELSIUS)
    var query by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    val filtered = remember(bodies, query) {
        val q = query.trim()
        if (q.isEmpty()) bodies else bodies.filter { body ->
            listOf(body.nameZh, body.nameEn, body.locationName, body.condition)
                .any { it.contains(q, ignoreCase = true) }
        }
    }
    val groups = filtered.groupBy { it.parentNameZh }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(XinghouTokens.ContentTop, XinghouTokens.ContentBottom),
                ),
            )
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.10f))
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.size(16.dp)) {
                    drawPath(
                        path = androidx.compose.ui.graphics.Path().apply {
                            moveTo(size.width * 0.72f, size.height * 0.18f)
                            lineTo(size.width * 0.28f, size.height * 0.5f)
                            lineTo(size.width * 0.72f, size.height * 0.82f)
                        },
                        color = XinghouTokens.TextPrimary,
                        style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
            }
            Text(
                text = "目的地",
                color = XinghouTokens.TextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.size(36.dp))
        }
        TextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("搜索天体或目的地", color = XinghouTokens.TextTertiary, fontSize = 14.sp) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(RoundedCornerShape(16.dp)),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.White.copy(alpha = 0.10f),
                unfocusedContainerColor = Color.White.copy(alpha = 0.08f),
                focusedTextColor = XinghouTokens.TextPrimary,
                unfocusedTextColor = XinghouTokens.TextPrimary,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                cursorColor = XinghouTokens.AccentYellow,
            ),
        )
        Spacer(Modifier.height(10.dp))
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            groups.forEach { (parentName, items) ->
                item(key = "header_$parentName") { SectionTitle(parentName) }
                items(items, key = { it.id }) { body ->
                    DestinationCard(
                        body = body,
                        unit = unit,
                        isSelected = selected?.id == body.id,
                        onClick = {
                            scope.launch {
                                weatherRepository.selectBody(body.id)
                                onSelected()
                            }
                        },
                    )
                }
            }
            if (filtered.isEmpty()) {
                item {
                    Text(
                        text = "没有匹配的目的地",
                        color = XinghouTokens.TextSecondary,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(
        text = title,
        color = XinghouTokens.TextSecondary,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
    )
}

@Composable
private fun DestinationCard(
    body: CelestialBody,
    unit: TemperatureUnit,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    GlassCard(
        modifier = Modifier.clickable(onClick = onClick),
        contentPadding = PaddingValues(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WeatherGlyph(
                    kind = if (isSelected) com.xinghou.core.model.WeatherGlyphKind.SUN
                    else com.xinghou.core.model.WeatherGlyphKind.CLOUD,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.size(10.dp))
                Column {
                    Text(
                        text = body.nameZh,
                        color = XinghouTokens.TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${body.primaryMetricLabel}  ${body.condition}",
                        color = XinghouTokens.TextSecondary,
                        fontSize = 12.sp,
                    )
                }
            }
            val tempText = TemperatureFormatter.format(body.temperatureC, unit)
            Text(
                text = tempText,
                color = XinghouTokens.TextPrimary,
                fontSize = 26.sp,
                fontWeight = FontWeight.Light,
            )
        }
    }
}
