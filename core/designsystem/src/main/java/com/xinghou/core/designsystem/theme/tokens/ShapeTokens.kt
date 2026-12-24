package com.xinghou.core.designsystem.theme.tokens

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

/** 形状与间距刻度（8dp 基准 + 关键 4dp 微距）。 */
object ShapeTokens {
    val RadiusXS = 4.dp
    val RadiusSM = 12.dp
    val RadiusMD = 20.dp
    val RadiusLG = 28.dp

    val Plate = RoundedCornerShape(RadiusMD)
    val PlateInset = RoundedCornerShape(RadiusSM)
    val Sheet = RoundedCornerShape(topStart = RadiusLG, topEnd = RadiusLG)
    val Full = RoundedCornerShape(percent = 50)
}

object SpaceTokens {
    val s1 = 4.dp
    val s2 = 8.dp
    val s3 = 12.dp
    val s4 = 16.dp
    val s5 = 20.dp
    val s6 = 24.dp
    val s7 = 32.dp
    val s8 = 40.dp
    val s9 = 48.dp
    val s10 = 64.dp
}
