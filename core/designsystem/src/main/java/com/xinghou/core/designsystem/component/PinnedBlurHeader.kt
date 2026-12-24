package com.xinghou.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xinghou.core.designsystem.theme.HeroPalette
import com.xinghou.core.designsystem.theme.XinghouLineHeight
import com.xinghou.core.designsystem.theme.XinghouTokens
import com.xinghou.core.designsystem.theme.XinghouType
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeChild

/**
 * 下滑后的吸顶毛玻璃栏。
 *
 * API 31+ 由 Haze 通过 RenderEffect 捕获下方滚动内容并做真实背景模糊，
 * 只模糊吸顶栏背后区域；API 26 至 30 自动退化为半透明 scrim。
 * 未传入 [hazeState] 时同样使用 scrim 退化样式。
 * 标题位置、栏高与淡入节奏按参考图固定，不要在业务页另起一套。
 */
@Composable
fun PinnedBlurHeader(
    title: String,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    palette: HeroPalette? = null,
    onClick: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(bottomStart = XinghouTokens.Space24, bottomEnd = XinghouTokens.Space24)
    val topTint = palette?.contentTop ?: XinghouTokens.HeaderBlurTop
    val midTint = palette?.top ?: XinghouTokens.HeaderBlurMid
    val bottomTint = palette?.mid ?: XinghouTokens.HeaderBlurBottom
    val scrim = Brush.verticalGradient(
        listOf(
            topTint.copy(alpha = 0.98f),
            midTint.copy(alpha = 0.94f),
            bottomTint.copy(alpha = 0.78f),
        ),
    )
    val hazeBackground = topTint.copy(alpha = 0.86f)
    val hazeTint = midTint.copy(alpha = 0.72f)
    val backdrop = if (hazeState != null) {
        Modifier.hazeChild(
            state = hazeState,
            shape = shape,
            style = HazeStyle(
                backgroundColor = hazeBackground,
                tints = listOf(HazeTint(hazeTint)),
                blurRadius = XinghouTokens.BlurRadius,
                noiseFactor = 0.05f,
            ),
        )
    } else {
        Modifier
            .blur(XinghouTokens.BlurRadius)
            .clip(shape)
            .background(scrim)
    }
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(XinghouTokens.TopBlurBarHeight)
            .pressScale(interaction, pressedScale = 0.99f)
            .clickable(
                enabled = onClick != null,
                interactionSource = interaction,
                indication = null,
            ) { onClick?.invoke() }
            .then(backdrop),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = XinghouTokens.Space24)
                .padding(bottom = XinghouTokens.Space22),
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                text = title,
                color = XinghouTokens.TextPrimary,
                fontSize = XinghouType.HeroTitle,
                lineHeight = XinghouLineHeight.HeroTitle,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (onClick != null) {
                Text(
                    text = " ⌄",
                    color = XinghouTokens.TextSecondary,
                    fontSize = XinghouType.CardTitle,
                )
            }
        }
    }
}
