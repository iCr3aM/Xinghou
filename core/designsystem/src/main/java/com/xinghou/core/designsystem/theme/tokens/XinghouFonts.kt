package com.xinghou.core.designsystem.theme.tokens

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.xinghou.core.designsystem.R

/**
 * 品牌字体：Sarasa UI SC（SIL OFL 1.1）三字重子集。
 * 子集由 scripts/build_font_subset.py 生成，许可见 app/src/main/assets/licenses/SarasaGothic-OFL.txt。
 */
object XinghouFonts {
    val family: FontFamily = FontFamily(
        Font(R.font.sarasa_ui_sc_light, FontWeight.Light),
        Font(R.font.sarasa_ui_sc_regular, FontWeight.Normal),
        Font(R.font.sarasa_ui_sc_semibold, FontWeight.SemiBold),
    )
}
