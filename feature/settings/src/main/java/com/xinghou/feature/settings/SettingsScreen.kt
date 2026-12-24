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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.xinghou.core.designsystem.component.GlassCard
import com.xinghou.core.designsystem.theme.XinghouLineHeight
import com.xinghou.core.designsystem.theme.XinghouTokens
import com.xinghou.core.designsystem.theme.XinghouType
import com.xinghou.core.domain.repository.SettingsRepository

/** 数据说明页：只保留必要的气候数据说明与来源署名。 */
@Composable
fun SettingsRoute(
    onBack: () -> Unit,
    settingsRepository: SettingsRepository? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(XinghouTokens.ContentTop, XinghouTokens.ContentBottom)))
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = XinghouTokens.PageHorizontalPadding, vertical = XinghouTokens.Space14),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .size(XinghouTokens.IconButtonSize)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.10f))
                    .clickable(onClick = onBack)
                    .semantics { contentDescription = "返回" },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.size(XinghouTokens.Space16)) {
                    drawPath(
                        path = androidx.compose.ui.graphics.Path().apply {
                            moveTo(size.width * 0.72f, size.height * 0.18f)
                            lineTo(size.width * 0.28f, size.height * 0.5f)
                            lineTo(size.width * 0.72f, size.height * 0.82f)
                        },
                        color = XinghouTokens.TextPrimary,
                        style = Stroke(width = XinghouTokens.GlyphStrokeHeavy.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
            }
            Text(
                text = "数据说明",
                color = XinghouTokens.TextPrimary,
                fontSize = XinghouType.PageTitle,
                lineHeight = XinghouLineHeight.PageTitle,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.size(XinghouTokens.IconButtonSize))
        }
        LazyColumn(
            contentPadding = PaddingValues(horizontal = XinghouTokens.PageHorizontalPadding, vertical = XinghouTokens.Space8),
            verticalArrangement = Arrangement.spacedBy(XinghouTokens.Space12),
        ) {
            item {
                GlassCard(contentPadding = PaddingValues(horizontal = XinghouTokens.Space18, vertical = XinghouTokens.Space16)) {
                    InfoRow("气候数据", "星候离线气候数据 v2.0")
                    InfoRow("地球参考", "内置离线气候引擎与本地观测资料")
                    InfoRow("资料归属", "NASA、USGS、IAU、PDS，版权归原机构")
                }
            }
            item {
                GlassCard(contentPadding = PaddingValues(horizontal = XinghouTokens.Space18, vertical = XinghouTokens.Space16)) {
                    Text(
                        text = "场景素材",
                        color = XinghouTokens.TextPrimary,
                        fontSize = XinghouType.Secondary,
                        lineHeight = XinghouLineHeight.Secondary,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(bottom = XinghouTokens.Space6),
                    )
                    sceneCredits.forEach { CreditRow(it) }
                }
            }
        }
    }
}

/** 场景底图素材署名，与 data/processed/offline_texture_manifest.json 一致。 */
private val sceneCredits = listOf(
    "珠穆朗玛峰（CC BY 4.0，Vyacheslav Argenberg）",
    "银河系中心黑洞 Sgr A*（CC BY 4.0，EHT Collaboration/ESO）",
    "室女座 M87*（CC BY 3.0，EHT Collaboration/ESO，eso1907a）",
    "金星 Venera 13 着陆全景（CC BY 2.0，Lunar and Planetary Institute）",
    "热木星概念图（CC BY 4.0，ESO/M. Kornmesser，eso2213a）",
    "超新星前身星 SN 1987A（CC BY 4.0，NASA/ESA/CSA，Webb NIRCam）",
    "磁星概念图（CC BY 4.0，ESA/Webb，NASA & CSA）",
    "银河系全景（CC BY 2.0，Steve Jurvetson）",
    "NASA/JPL/ESA/NOAA/USGS 公有领域影像：火星耶泽罗、Apollo 月面、水星 MESSENGER、木星 Juno、土星 Cassini、天王星/海王星 Voyager、冥王星 New Horizons、太阳 SDO/AIA、深海 NOAA、开普勒-452b、K2-18 b、蟹状星云、土卫六、木卫一 Galileo、土卫二 Cassini、55 Cnc e 概念图。",
)

@Composable
private fun CreditRow(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = XinghouTokens.Space4),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = text,
            color = XinghouTokens.TextSecondary,
            fontSize = XinghouType.Compact,
            lineHeight = XinghouLineHeight.Compact,
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = XinghouTokens.Space6),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            color = XinghouTokens.TextSecondary,
            fontSize = XinghouType.Compact,
            lineHeight = XinghouLineHeight.Compact,
            modifier = Modifier.padding(end = XinghouTokens.Space12),
        )
        Text(
            text = value,
            color = XinghouTokens.TextPrimary,
            fontSize = XinghouType.Secondary,
            lineHeight = XinghouLineHeight.Secondary,
            modifier = Modifier.weight(1f),
        )
    }
}
