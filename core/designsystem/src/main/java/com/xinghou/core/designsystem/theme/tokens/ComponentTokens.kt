package com.xinghou.core.designsystem.theme.tokens

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 第 3 层组件令牌：只允许对应组件引用。 */
object ComponentTokens {
    object Hero {
        val titleRowHeight = 32.dp
        val descriptorRowHeight = 18.dp
        val statusRowHeight = 24.dp
        val minTemp = 24
        val maxTemp = 104
        // 三段基线高度预算：先保留各角色最小行高与最小行盒，再按份额分配余量，四者和为 1.0
        const val titleBudgetShare = 0.06f
        const val captionBudgetShare = 0.04f
        const val statusBudgetShare = 0.04f
        const val tempBudgetShare = 0.86f
    }

    object ThreeDay {
        val rowHeight = 40.dp
        val rowHeightCompact = 36.dp
        val labelWidth = 44.dp
        val labelWidthCompact = 38.dp
        val labelWidthLarge = 56.dp
        val labelWidthCompactLarge = 52.dp
        val tempWidth = 44.dp
        val tempWidthCompact = 40.dp
        val tempWidthLarge = 64.dp
        val tempWidthCompactLarge = 60.dp
        val glyphSize = 24.dp
        val glyphSizeCompact = 20.dp
        val rangeBarHeight = 4.dp
    }

    object Hourly {
        val curveBandHeight = 44.dp
        val minColumnWidth = 62.dp
    }

    object Details {
        val cellHeight = 164.dp
        val instrumentHeight = 44.dp
        val captionMinHeight = 32.dp
    }

    object Advice {
        val tileHeight = 88.dp
        val iconSize = 28.dp
        val tileGap = 8.dp
        val columns = 3
        val columnsWide = 6
    }

    object Sheet {
        val headerHeight = 52.dp
        val closeTouch = 48.dp
    }

    object Dock {
        val buttonSize = 52.dp
        val pillHeight = 48.dp
        val dotHeight = 6.dp
        val dotWidth = 6.dp
        val dotActiveWidth = 18.dp
    }

    object Manage {
        val cardHeight = 112.dp
        val corner = 20.dp
        val swipeRevealWidth = 80.dp
        val rightColumnMaxWidth = 120.dp
        val rightColumnMaxWidthLarge = 136.dp
        val rangeMaxWidth = 112.dp
        val rangeMaxWidthLarge = 128.dp
    }

    object Add {
        val horizontalPadding = 16.dp
        val horizontalPaddingLarge = 12.dp
        val gridGapLarge = 8.dp
    }

    object Alert {
        val severityBarWidth = 3.dp
    }
}

data class ThreeDayColumnWidths(
    val labelWidth: Dp,
    val tempWidth: Dp,
    val glyphSize: Dp,
    val rowMinHeight: Dp,
)

/** 3 日预报按字号断点放宽标签与温度列宽，避免大字号下裁字。 */
fun threeDayColumnWidths(compact: Boolean, textScale: Float): ThreeDayColumnWidths {
    val large = textScale >= 1.5f
    return ThreeDayColumnWidths(
        labelWidth = when {
            large && compact -> ComponentTokens.ThreeDay.labelWidthCompactLarge
            large -> ComponentTokens.ThreeDay.labelWidthLarge
            compact -> ComponentTokens.ThreeDay.labelWidthCompact
            else -> ComponentTokens.ThreeDay.labelWidth
        },
        tempWidth = when {
            large && compact -> ComponentTokens.ThreeDay.tempWidthCompactLarge
            large -> ComponentTokens.ThreeDay.tempWidthLarge
            compact -> ComponentTokens.ThreeDay.tempWidthCompact
            else -> ComponentTokens.ThreeDay.tempWidth
        },
        glyphSize = if (compact) ComponentTokens.ThreeDay.glyphSizeCompact else ComponentTokens.ThreeDay.glyphSize,
        rowMinHeight = if (compact) ComponentTokens.ThreeDay.rowHeightCompact else ComponentTokens.ThreeDay.rowHeight,
    )
}

data class ManageCardTextPolicy(
    val rightColumnMaxWidth: Dp,
    val rangeMaxWidth: Dp,
    val rangeMaxLines: Int,
)

/** 管理页卡片右侧温度列：大字号下放宽列宽并允许区间换行，避免裁切。 */
fun manageCardTextPolicy(textScale: Float): ManageCardTextPolicy {
    val large = textScale >= 1.5f
    return ManageCardTextPolicy(
        rightColumnMaxWidth = if (large) ComponentTokens.Manage.rightColumnMaxWidthLarge else ComponentTokens.Manage.rightColumnMaxWidth,
        rangeMaxWidth = if (large) ComponentTokens.Manage.rangeMaxWidthLarge else ComponentTokens.Manage.rangeMaxWidth,
        rangeMaxLines = if (large) 2 else 1,
    )
}

data class AddDestinationCardPolicy(
    val titleMinLines: Int,
    val titleMaxLines: Int,
    val horizontalPadding: Dp,
    val gridHorizontalGap: Dp,
)

/** 添加页胶囊卡片：大字号下标题保留两行高度并按需收紧内边距与列间距，避免长标题裁切与同排错位。 */
fun addDestinationCardPolicy(textScale: Float): AddDestinationCardPolicy {
    val wrapTitle = textScale >= 1.5f
    val denseLarge = textScale >= 1.5f
    return AddDestinationCardPolicy(
        titleMinLines = if (wrapTitle) 2 else 1,
        titleMaxLines = if (wrapTitle) 2 else 1,
        horizontalPadding = if (denseLarge) ComponentTokens.Add.horizontalPaddingLarge else ComponentTokens.Add.horizontalPadding,
        gridHorizontalGap = if (denseLarge) ComponentTokens.Add.gridGapLarge else LayoutTokens.itemGap,
    )
}

data class InstrumentTextPolicy(
    val titleMinLines: Int,
    val titleMaxLines: Int,
    val valueMaxLines: Int,
)

/** 观测仪表：大字号下标题保留两行等高、数值允许两行完整显示，避免四列基线错位与裁切。 */
fun instrumentTextPolicy(textScale: Float): InstrumentTextPolicy {
    val large = textScale >= 1.5f
    return InstrumentTextPolicy(
        titleMinLines = if (large) 2 else 1,
        titleMaxLines = 2,
        valueMaxLines = if (large) 2 else 1,
    )
}

/** Hero 温度字身可用高度：按温度区域高度与字身比例反推最大字身，避免挤压底部状态行。 */
fun heroTemperatureFontHeightDp(
    availableHeightDp: Float,
    fillFraction: Float = 0.95f,
    fontMetricRatio: Float = 1.25f,
): Float = if (availableHeightDp <= 0f) 0f else availableHeightDp * fillFraction / fontMetricRatio

/** Hero 最小高度：窄屏或横屏/宽屏大字号时抬高，避免温度与状态行被压缩。 */
fun heroMinHeightDp(
    compact: Boolean,
    landscape: Boolean,
    textScale: Float,
    wide: Boolean = false,
): Dp = when {
    (landscape || wide) && textScale >= 1.5f -> 240.dp
    landscape -> 176.dp
    compact && textScale >= 1.5f -> 280.dp
    else -> 220.dp
}

/** Hero 高度策略：按屏高比例与最小高度取整，并限制在 560dp 内。 */
fun heroHeightDp(
    screenHeightDp: Float,
    compact: Boolean,
    wide: Boolean,
    landscape: Boolean,
    textScale: Float,
    statusBarInsetDp: Float = 0f,
): Dp {
    val fraction = when {
        wide || landscape -> LayoutTokens.heroHeightFractionLandscape
        compact -> LayoutTokens.heroHeightFractionCompact
        else -> LayoutTokens.heroHeightFraction
    }
    val minHeight = if (landscape) {
        heroMinHeightDp(compact, landscape = true, textScale = textScale, wide = wide) + statusBarInsetDp.dp
    } else {
        heroMinHeightDp(compact, landscape = false, textScale = textScale, wide = wide)
    }
    return (screenHeightDp.dp * fraction).coerceAtLeast(minHeight).coerceAtMost(560.dp)
}
