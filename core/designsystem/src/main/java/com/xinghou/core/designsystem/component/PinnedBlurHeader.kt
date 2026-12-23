package com.xinghou.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xinghou.core.designsystem.theme.XinghouTokens

/**
 * 下滑后的吸顶毛玻璃栏。
 *
 * 骨架先用「模糊层 + 深色半透明 scrim」表达层级；正式实现时把 blurLayer 替换为
 * Android 12+ RenderEffect / Haze 的真实 backdrop blur，API 26-30 保留当前 scrim 退化。
 * 注意：标题位置、栏高与 180ms 淡入节奏已经按参考图固定，不要在业务页另起一套。
 */
@Composable
fun PinnedBlurHeader(
    title: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(XinghouTokens.TopBlurBarHeight)
            .clip(RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp))
            .clickable(enabled = onClick != null) { onClick?.invoke() },
    ) {
        // TODO(P0): replace with true backdrop blur (RenderEffect / Haze) on API 31+.
        Box(
            modifier = Modifier
                .matchParentSize()
                .blur(XinghouTokens.BlurRadius)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xF21B233E),
                            Color(0xD91D2541),
                            Color(0x80151B35),
                        ),
                    ),
                ),
        )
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