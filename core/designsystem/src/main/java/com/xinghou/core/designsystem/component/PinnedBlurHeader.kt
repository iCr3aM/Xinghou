package com.xinghou.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xinghou.core.designsystem.theme.tokens.LayoutTokens
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.designsystem.theme.tokens.XinghouTypeScale
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeChild

/** 下滑后吸顶的极简标题栏：56dp、左对齐 20dp、纯文字 + 小箭头，无大圆角色块。 */
@Composable
fun PinnedBlurHeader(
    title: String,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    onClick: (() -> Unit)? = null,
) {
    val colors = LocalXinghouColors.current
    val interaction = remember { MutableInteractionSource() }
    val backdrop = if (hazeState != null) {
        Modifier.hazeChild(
            state = hazeState,
            shape = RectangleShape,
            style = HazeStyle(
                backgroundColor = colors.canvas,
                tint = HazeTint(Color(0xFF0E1117).copy(alpha = 0.72f)),
                blurRadius = 24.dp,
                noiseFactor = 0f,
            ),
        )
    } else {
        Modifier
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(backdrop)
            .background(colors.canvas.copy(alpha = 0.96f))
            .statusBarsPadding()
            .height(LayoutTokens.topBlurBarHeight)
            .clickable(
                enabled = onClick != null,
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
            ) { onClick?.invoke() }
            .semantics { if (onClick != null) contentDescription = "快速切换或管理目的地" },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = LayoutTokens.contentMaxWidth)
                .fillMaxWidth()
                .fillMaxHeight()
                .padding(horizontal = LayoutTokens.pageHorizontalPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start,
        ) {
            val titleWidth = minOf(LocalConfiguration.current.screenWidthDp, LayoutTokens.contentMaxWidth.value.toInt()).dp -
                LayoutTokens.pageHorizontalPadding * 2 - 18.dp
            val titleSp = autoFitSp(
                title,
                titleWidth.coerceAtLeast(120.dp),
                XinghouTypeScale.CardTitle.fontSize.value + 1f,
                8f,
            )
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    color = colors.inkPrimary,
                    fontSize = titleSp.sp,
                    lineHeight = (titleSp * 1.25f).sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (onClick != null) {
                    Spacer(Modifier.size(4.dp))
                    ObservatoryGlyph(ObservatoryIcon.CHEVRON_DOWN, Modifier.size(15.dp), color = colors.inkSecondary)
                }
            }
        }
    }
}
