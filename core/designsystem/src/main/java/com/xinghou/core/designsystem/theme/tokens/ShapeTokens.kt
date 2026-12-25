package com.xinghou.core.designsystem.theme.tokens

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

/** 形状与间距刻度（8dp 基准 + 关键 4dp 微距）。 */
object ShapeTokens {
    val RadiusSM = 12.dp
    val RadiusLG = 28.dp

    val PlateInset = RoundedCornerShape(RadiusSM)
    val Sheet = RoundedCornerShape(topStart = RadiusLG, topEnd = RadiusLG)
    val Full = RoundedCornerShape(percent = 50)
}
