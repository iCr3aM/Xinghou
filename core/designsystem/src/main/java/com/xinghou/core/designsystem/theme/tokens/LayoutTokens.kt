package com.xinghou.core.designsystem.theme.tokens

import androidx.compose.ui.unit.dp

/** 页面比例与断点令牌；与设计文档第 4 / 6 节保持一致，由 audit_metrics.py 校验。 */
object LayoutTokens {
    const val heroHeightFraction = 0.38f
    const val heroHeightFractionCompact = 0.36f
    const val heroHeightFractionLandscape = 0.32f

    const val fifteenDaySheetHeightFraction = 0.94f

    val pageHorizontalPadding = 20.dp
    val pageHorizontalPaddingCompact = 20.dp
    val pageHorizontalPaddingWide = 24.dp
    val cardSpacing = 24.dp
    val cardInnerPadding = 16.dp
    val sectionSpacing = 24.dp
    val itemGap = 12.dp
    val rowGap = 8.dp

    val contentMaxWidth = 720.dp
    val manageMaxWidth = 840.dp
    val sheetMaxWidth = 560.dp
    val dockMaxWidth = 420.dp
    val touchTargetMin = 48.dp

    val topBlurBarHeight = 56.dp
    val dockOverlayHeight = 76.dp
    val listBottomInset = 16.dp
    val sheetContentBottomPadding = 20.dp
    val sectionLabelHeight = 20.dp
    val sheetTopCorner = 28.dp
    val cardCorner = 20.dp
    val innerCorner = 12.dp
    val maxDestinations = 10
}
