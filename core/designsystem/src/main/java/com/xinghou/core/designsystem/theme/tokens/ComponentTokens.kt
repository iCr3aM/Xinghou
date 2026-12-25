package com.xinghou.core.designsystem.theme.tokens

import androidx.compose.ui.unit.dp

/** 第 3 层组件令牌：只允许对应组件引用。 */
object ComponentTokens {
    object Plate {
        val innerPadding = 16.dp
        val corner = 20.dp
        val hairline = 1.dp
    }

    object Hero {
        val contentInset = 20.dp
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
        val tempWidth = 44.dp
        val tempWidthCompact = 40.dp
        val glyphSize = 24.dp
        val glyphSizeCompact = 20.dp
        val rangeBarHeight = 4.dp
    }

    object Hourly {
        val curveBandHeight = 44.dp
        val titleRowHeight = 24.dp
        val timeRowHeight = 18.dp
        val tempRowHeight = 22.dp
        val glyphSize = 24.dp
        val windRowHeight = 18.dp
        val columnWidth = 68.dp
        val visibleColumns = 5
        val visibleColumnsWide = 7
        val maxShowcases = 25
        val minColumnWidth = 62.dp
    }

    object Details {
        val cardMinHeight = 148.dp
        val cellHeight = 164.dp
        val instrumentHeight = 44.dp
        val captionMinHeight = 32.dp
        val valueSize = 30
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
        val bottomPadding = 20.dp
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
    }

    object FifteenDay {
        val trendHeight = 112.dp
        val rowMinHeight = 64.dp
        val aqiEnabled = false
    }

    object Alert {
        val severityBarWidth = 3.dp
        val bodyMaxLines = 3
    }
}
