package com.xinghou.core.designsystem.theme.tokens

import androidx.compose.ui.unit.dp

/** 页面比例与断点令牌；与设计文档第 4 / 6 节保持一致，由 audit_metrics.py 校验。 */
object LayoutTokens {
    const val heroHeightFraction = 0.40f
    const val heroHeightFractionCompact = 0.36f
    const val heroHeightFractionLandscape = 0.34f

    const val threeDayStartMin = 0.42f
    const val threeDayStartMax = 0.45f

    const val fifteenDaySheetHeightFraction = 0.94f
    const val fifteenDayCardHeightFraction = 0.61f

    val pageHorizontalPadding = 20.dp
    val pageHorizontalPaddingCompact = 16.dp
    val pageHorizontalPaddingWide = 24.dp
    val cardSpacing = 12.dp
    val cardInnerPadding = 20.dp
    val sectionSpacing = 24.dp

    val contentMaxWidth = 720.dp
    val manageMaxWidth = 840.dp
    val sheetMaxWidth = 560.dp
    val dockMaxWidth = 420.dp
    val touchTargetMin = 48.dp

    val topBlurBarHeight = 72.dp
    val sheetTopCorner = 28.dp
    val cardCorner = 20.dp
    val innerCorner = 12.dp
    val maxDestinations = 10
}
