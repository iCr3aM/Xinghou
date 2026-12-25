package com.xinghou.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.xinghou.core.designsystem.theme.tokens.ComponentTokens
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.designsystem.theme.tokens.ShapeTokens

/**
 * 观测片：不透明哑光内容容器，顶部 1px 高光 + 发丝线描边，不随场景漂移。
 */
@Composable
fun Plate(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(ComponentTokens.Plate.innerPadding),
    raised: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalXinghouColors.current
    val fill = if (raised) colors.plateRaised else colors.plate
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(ShapeTokens.Plate)
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.045f),
                        fill,
                        fill,
                    ),
                ),
            )
            .border(ComponentTokens.Plate.hairline, colors.hairlineStrong, ShapeTokens.Plate)
            .padding(contentPadding),
        content = content,
    )
}

/** 编辑式发丝分隔线：1dp、无圆角，用来替代整块卡片容器。 */
@Composable
fun Hairline(modifier: Modifier = Modifier, color: Color = LocalXinghouColors.current.divider) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(color),
    )
}

/** 内嵌瓦片 / 胶囊容器（12dp 圆角）。 */
@Composable
fun PlateInset(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalXinghouColors.current
    Column(
        modifier = modifier
            .clip(ShapeTokens.PlateInset)
            .background(colors.plateRaised)
            .border(1.dp, colors.hairline, ShapeTokens.PlateInset)
            .padding(contentPadding),
        content = content,
    )
}
