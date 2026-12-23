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
import androidx.compose.ui.unit.sp
import com.xinghou.core.designsystem.theme.XinghouTokens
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
    onClick: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)
    val scrim = Brush.verticalGradient(
        listOf(
            Color(0xF21B233E),
            Color(0xD91D2541),
            Color(0x80151B35),
        ),
    )
    val backdrop = if (hazeState != null) {
        Modifier.hazeChild(
            state = hazeState,
            shape = shape,
            style = HazeStyle(
                backgroundColor = Color(0xB31B233E),
                tints = listOf(HazeTint(Color(0x991D2541))),
                blurRadius = XinghouTokens.BlurRadius,
                noiseFactor = 0.06f,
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
                .padding(horizontal = 24.dp)
                .padding(bottom = 22.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                text = title,
                color = XinghouTokens.TextPrimary,
                fontSize = 22.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (onClick != null) {
                Text(
                    text = " ⌄",
                    color = XinghouTokens.TextSecondary,
                    fontSize = 16.sp,
                )
            }
        }
    }
}
