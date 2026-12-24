package com.xinghou.core.designsystem.theme.tokens

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/** 统一排版角色：所有界面文案必须引用本表，不得散落裸 sp。 */
object XinghouTypeScale {
    // Sarasa UI SC 子集实测含 tnum，无 lnum 特性；默认字形已为等高数字。
    private val tabular = "tnum"

    private fun role(
        size: TextUnit,
        line: TextUnit,
        weight: FontWeight,
        tracking: TextUnit = 0.sp,
        family: FontFamily = XinghouFonts.family,
    ) = TextStyle(
        fontFamily = family,
        fontWeight = weight,
        fontSize = size,
        lineHeight = line,
        letterSpacing = tracking,
        fontFeatureSettings = tabular,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )

    val DisplayTemp = role(104.sp, 100.sp, FontWeight.Light, (-2).sp)
    val TempUnit = role(40.sp, 44.sp, FontWeight.Light)
    val PageTitle = role(24.sp, 30.sp, FontWeight.SemiBold, (-0.5).sp)
    val SheetTitle = role(20.sp, 26.sp, FontWeight.SemiBold)
    val Kicker = role(12.sp, 16.sp, FontWeight.SemiBold, 0.7.sp)
    val CardTitle = role(16.sp, 22.sp, FontWeight.SemiBold)
    val Body = role(15.sp, 22.sp, FontWeight.Normal)
    val Condition = role(14.sp, 20.sp, FontWeight.Normal)
    val Caption = role(12.sp, 16.sp, FontWeight.Normal)
    val Micro = role(11.sp, 14.sp, FontWeight.SemiBold, 0.2.sp)
    val Metric = role(30.sp, 34.sp, FontWeight.Light)
    val NumericS = role(14.sp, 18.sp, FontWeight.Normal)
    val Button = role(14.sp, 20.sp, FontWeight.SemiBold)

    fun displayTempFor(widthDp: Int): TextStyle = when {
        widthDp < 340 -> DisplayTemp.copy(fontSize = 84.sp, lineHeight = 84.sp)
        widthDp < 380 -> DisplayTemp.copy(fontSize = 94.sp, lineHeight = 92.sp)
        else -> DisplayTemp
    }
}
