package com.xinghou.feature.weather.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xinghou.core.designsystem.component.ObservatoryGlyph
import com.xinghou.core.designsystem.component.ObservatoryIcon
import com.xinghou.core.designsystem.component.sharedCityElement
import com.xinghou.core.designsystem.component.XinghouText
import com.xinghou.core.designsystem.component.adaptiveMinLineHeightDp
import com.xinghou.core.designsystem.component.xinghouClickable
import com.xinghou.core.designsystem.theme.MotionAnimatedContent
import com.xinghou.core.designsystem.theme.tokens.AdaptiveTextRole
import com.xinghou.core.designsystem.theme.tokens.AdaptiveTextTokens
import com.xinghou.core.designsystem.theme.tokens.ComponentTokens
import com.xinghou.core.designsystem.theme.tokens.LayoutTokens
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.designsystem.theme.tokens.heroTemperatureFontHeightDp
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.SceneThemeSpec
import com.xinghou.core.model.TemperatureFormatter
import com.xinghou.core.model.TemperatureUnit
import com.xinghou.core.scene.heroPalette

/**
 * 首页 Hero 文字层：场景由页面级固定 [com.xinghou.core.weatherscene.WeatherSceneHost] 承载，
 * 这里只负责标题/温度/状态排版与顶部文字保护渐变，不创建任何 GL Surface。
 */
@Composable
internal fun HomeHero(
    body: CelestialBody,
    scene: SceneThemeSpec,
    heroHeight: Dp,
    contentWidthDp: Dp,
    contentInset: Dp = LayoutTokens.pageHorizontalPadding,
    maxTempOverride: Float? = null,
    unit: TemperatureUnit,
    paused: Boolean,
    onTitleClick: () -> Unit,
    onToggleUnit: () -> Unit,
    heroSemanticsHidden: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val colors = LocalXinghouColors.current
    val density = LocalDensity.current
    val palette = remember(body) { heroPalette(body) }
    // 柔和文字阴影：只用于压在场景之上的 Hero 文字，在亮云等浅色背景上保持可读而不显生硬
    val heroTextShadow = remember(density) {
        Shadow(
            color = Color.Black.copy(alpha = 0.46f),
            offset = Offset(0f, with(density) { 1.5.dp.toPx() }),
            blurRadius = with(density) { 11.dp.toPx() },
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = heroHeight)
            .then(if (heroSemanticsHidden) Modifier.clearAndSetSemantics {} else Modifier),
    ) {
        // 顶部文字保护渐变；底部透明，让场景与页面连续背景自然衔接。
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        0f to palette.contentTop.copy(alpha = 0.86f),
                        0.28f to Color.Transparent,
                        1f to Color.Transparent,
                    ),
                ),
        )
        val widthDp = contentWidthDp
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentAlignment = Alignment.Center,
        ) {
            // 固定三段基线：标题贴顶、温度贴底（状态带上方 8dp）、状态带贴底。
            val fixedVertical = 8.dp + 4.dp + 8.dp + 8.dp + 12.dp
            val availableForText = (maxHeight - fixedVertical).coerceAtLeast(0.dp)
            fun lineRatio(role: AdaptiveTextRole): Float =
                role.base.lineHeight.value / role.base.fontSize.value
            val titleMinLine = adaptiveMinLineHeightDp(AdaptiveTextTokens.HeroTitle, density)
            val captionMinLine = adaptiveMinLineHeightDp(AdaptiveTextTokens.HeroCaption, density)
            val statusMinLine = adaptiveMinLineHeightDp(AdaptiveTextTokens.HeroStatus, density)
            val tempMinLine = adaptiveMinLineHeightDp(AdaptiveTextTokens.HeroTemp, density)
            val titleMinBox = maxOf(ComponentTokens.Hero.titleRowHeight, titleMinLine)
            val captionMinBox = maxOf(ComponentTokens.Hero.descriptorRowHeight, captionMinLine)
            val statusMinBox = maxOf(ComponentTokens.Hero.statusRowHeight, statusMinLine)
            val reservedMin = titleMinBox + captionMinBox + statusMinBox + tempMinLine
            val freeDp = (availableForText - reservedMin).coerceAtLeast(0.dp)
            fun capSp(role: AdaptiveTextRole, minLine: Dp, share: Float): Float {
                val lineDp = minLine + freeDp * share
                return with(density) { lineDp.toSp().value } / lineRatio(role)
            }
            val titleMaxSp = minOf(
                AdaptiveTextTokens.HeroTitle.base.fontSize.value,
                capSp(AdaptiveTextTokens.HeroTitle, titleMinBox, ComponentTokens.Hero.titleBudgetShare),
            ).coerceAtLeast(AdaptiveTextTokens.HeroTitle.minSp)
            val captionMaxSp = minOf(
                AdaptiveTextTokens.HeroCaption.base.fontSize.value,
                capSp(AdaptiveTextTokens.HeroCaption, captionMinBox, ComponentTokens.Hero.captionBudgetShare),
            ).coerceAtLeast(AdaptiveTextTokens.HeroCaption.minSp)
            val statusMaxSp = minOf(
                AdaptiveTextTokens.HeroStatus.base.fontSize.value,
                capSp(AdaptiveTextTokens.HeroStatus, statusMinBox, ComponentTokens.Hero.statusBudgetShare),
            ).coerceAtLeast(AdaptiveTextTokens.HeroStatus.minSp)
            val tempHeightCapSp = capSp(
                AdaptiveTextTokens.HeroTemp,
                tempMinLine,
                ComponentTokens.Hero.tempBudgetShare,
            )
            Column(
                modifier = Modifier
                    .widthIn(max = LayoutTokens.contentMaxWidth)
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .padding(horizontal = contentInset)
                    .padding(top = 8.dp, bottom = 12.dp),
            ) {
                Row(
                    modifier = Modifier
                        .sharedCityElement(body.id)
                        .heightIn(min = ComponentTokens.Hero.titleRowHeight)
                        .xinghouClickable(onClick = onTitleClick, pressedScale = 0.97f, contentDescription = "目的地管理"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    XinghouText(
                        text = body.displayTitle,
                        role = AdaptiveTextTokens.HeroTitle,
                        color = colors.inkPrimary,
                        maxWidth = (widthDp - 26.dp).coerceAtLeast(80.dp),
                        maxLines = 1,
                        maxSp = titleMaxSp,
                        shadow = heroTextShadow,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.size(8.dp))
                    ObservatoryGlyph(ObservatoryIcon.CHEVRON_DOWN, Modifier.size(18.dp), color = colors.inkSecondary)
                }
                Spacer(Modifier.height(4.dp))
                Box(
                    modifier = Modifier.heightIn(min = ComponentTokens.Hero.descriptorRowHeight),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    XinghouText(
                        text = body.primaryMetricLabel,
                        role = AdaptiveTextTokens.HeroCaption,
                        color = colors.inkSecondary,
                        maxWidth = widthDp,
                        maxLines = 1,
                        maxSp = captionMaxSp,
                        shadow = heroTextShadow,
                    )
                }
                Spacer(Modifier.height(8.dp))
                val temperatureText = TemperatureFormatter.formatBody(body, unit)
                val maxTemp = maxTempOverride ?: with(density) { widthDp.value }.let { w ->
                    when {
                        w < 320f -> 78f
                        w < 360f -> 86f
                        w < 400f -> 94f
                        else -> ComponentTokens.Hero.maxTemp.toFloat()
                    }
                }
                val tempRole = AdaptiveTextTokens.HeroTemp
                BoxWithConstraints(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.BottomStart,
                ) {
                    val heightCapSp = with(density) {
                        heroTemperatureFontHeightDp(maxHeight.value).dp.toSp().value
                    }
                    val resolvedTempMaxSp = minOf(maxTemp, tempHeightCapSp, heightCapSp)
                        .coerceAtLeast(tempRole.minSp)
                    MotionAnimatedContent(
                        targetState = temperatureText,
                        label = "heroTemperature",
                    ) { text ->
                        XinghouText(
                            text = text,
                            role = tempRole,
                            color = colors.inkPrimary,
                            fontWeight = FontWeight.Light,
                            maxWidth = widthDp,
                            maxLines = 1,
                            maxSp = resolvedTempMaxSp,
                            shadow = heroTextShadow,
                            modifier = Modifier
                                .xinghouClickable(
                                    onClick = onToggleUnit,
                                    pressedScale = 0.98f,
                                    contentDescription = "当前温度，点击切换温度单位",
                                )
                                .semantics { },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                val statusLine = "${body.condition}  最高 ${TemperatureFormatter.formatBodyHigh(body, unit)}  最低 ${TemperatureFormatter.formatBodyLow(body, unit)}"
                Box(
                    modifier = Modifier.heightIn(min = ComponentTokens.Hero.statusRowHeight),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    XinghouText(
                        text = statusLine,
                        role = AdaptiveTextTokens.HeroStatus,
                        color = colors.inkPrimary,
                        maxWidth = widthDp,
                        maxLines = 1,
                        maxSp = statusMaxSp,
                        shadow = heroTextShadow,
                    )
                }
            }
        }
    }
}
