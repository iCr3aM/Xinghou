package com.xinghou.core.designsystem.theme.tokens

import androidx.compose.ui.unit.dp

/** 第 3 层组件令牌：只允许对应组件引用。 */
object ComponentTokens {
    object Plate {
        val innerPadding = 20.dp
        val corner = 20.dp
        val hairline = 1.dp
    }

    object Hero {
        val contentInset = 24.dp
        val titleRowHeight = 32.dp
        val descriptorRowHeight = 18.dp
        val statusRowHeight = 24.dp
        val pillHeight = 32.dp
        val minTemp = 64
        val maxTemp = 104
    }

    object ThreeDay {
        val rowHeight = 40.dp
        val labelWidth = 44.dp
        val labelWidthCompact = 38.dp
        val conditionWidth = 64.dp
        val conditionWidthCompact = 56.dp
        val tempWidth = 44.dp
        val tempWidthCompact = 36.dp
        val glyphSize = 24.dp
        val glyphSizeCompact = 20.dp
        val rangeBarHeight = 4.dp
        val buttonHeight = 44.dp
        val cardHeight = 176.dp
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
    }

    object Details {
        val cardMinHeight = 148.dp
        val instrumentHeight = 48.dp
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
        val headerHeight = 56.dp
        val bottomPadding = 20.dp
        val closeTouch = 48.dp
    }

    object Dock {
        val buttonSize = 52.dp
        val pillHeight = 44.dp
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
        val cardCorner = 20.dp
        val curveBandHeight = 128.dp
        val visibleColumns = 5
        val todayColumnIndex = 1
        val aqiEnabled = false
    }

    object Alert {
        val minHeight = 96.dp
        val severityBarWidth = 3.dp
        val iconSize = 24.dp
        val bodyMaxLines = 3
    }
}
