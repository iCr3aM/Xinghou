package com.xinghou.feature.settings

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.xinghou.core.designsystem.theme.XinghouTokens
import com.xinghou.core.domain.repository.SettingsRepository
import com.xinghou.core.model.TemperatureUnit

@Composable
fun SettingsRoute(
    settingsRepository: SettingsRepository,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val unit by settingsRepository.observeTemperatureUnit()
        .collectAsStateWithLifecycle(initialValue = TemperatureUnit.CELSIUS)
    val unitLabel = if (unit == TemperatureUnit.FAHRENHEIT) "华氏度 °F  点击首页温度可切换" else "摄氏度 °C  点击首页温度可切换"
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(XinghouTokens.ContentTop, XinghouTokens.ContentBottom)))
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
                text = "设置与数据说明",
                color = XinghouTokens.TextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.size(36.dp))
        }
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                InfoCard("关于星候") {
                    InfoRow("星候", "未来任意目的地的日常天气参考")
                    InfoRow("当前版本", "1.0.0-alpha01")
                    InfoRow("目录版本", "catalog_v10  schema 1.0")
                }
            }
            item {
                InfoCard("显示与语言") {
                    InfoRow("语言", "中文优先  支持英文")
                    InfoRow("温度单位", unitLabel)
                    InfoRow("主题", "深色沉浸")
                }
            }
            item {
                InfoCard("数据来源与署名") {
                    InfoRow("天气引擎", "星候离线气候引擎  v1.0")
                    InfoRow("地球资料", "Weather data by Open-Meteo.com  CC BY 4.0")
                    InfoRow("天体资料", "NASA  USGS  IAU  PDS  MEDA  Diviner  VIRA")
                    InfoRow("口径说明", "资料版权归原机构所有，不代表官方背书")
                }
            }
            item {
                InfoCard("更新信息") {
                    InfoRow("目录整理日期", "2026-12-23")
                    InfoRow("目录版本", "catalog_v10  schema 1.0")
                    InfoRow("数据来源链接", "open-meteo.com")
                }
            }
        }
    }
}

@Composable
private fun InfoCard(
    title: String,
    content: @Composable () -> Unit,
) {
    GlassCard(contentPadding = PaddingValues(18.dp)) {
        Text(
            text = title,
            color = XinghouTokens.TextPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(12.dp))
        content()
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Text(text = label, color = XinghouTokens.TextSecondary, fontSize = 13.sp)
        Spacer(Modifier.size(12.dp))
        Text(
            text = value,
            color = XinghouTokens.TextPrimary,
            fontSize = 13.sp,
            modifier = Modifier.weight(1f),
        )
    }
}
