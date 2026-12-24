package com.xinghou.core.designsystem.component

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.xinghou.core.designsystem.theme.tokens.ComponentTokens
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors

/**
 * 兼容旧调用方的观测片入口：不再使用透明玻璃叠层，统一委托给 [Plate]。
 * 过渡期后由业务组件直接调用 Plate / PlateInset，该类随 R2 完成后删除。
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(ComponentTokens.Plate.innerPadding),
    tint: Color = Color.Unspecified,
    stroke: Color = Color.Unspecified,
    content: @Composable ColumnScope.() -> Unit,
) {
    @Suppress("UNUSED_EXPRESSION")
    tint
    @Suppress("UNUSED_EXPRESSION")
    stroke
    Plate(
        modifier = modifier,
        contentPadding = contentPadding,
        content = content,
    )
}
