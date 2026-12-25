package com.xinghou.core.designsystem.theme.tokens

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveLayoutPolicyTest {

    @Test
    fun threeDayWidthsKeepLabelAndTemperatureCompleteAcrossForms() {
        val regularCompact = threeDayColumnWidths(compact = true, textScale = 1f)
        assertEquals(ComponentTokens.ThreeDay.labelWidthCompact, regularCompact.labelWidth)
        assertEquals(ComponentTokens.ThreeDay.tempWidthCompact, regularCompact.tempWidth)

        val mediumCompact = threeDayColumnWidths(compact = true, textScale = 1.5f)
        assertEquals(ComponentTokens.ThreeDay.labelWidthCompact, mediumCompact.labelWidth)
        assertEquals(ComponentTokens.ThreeDay.tempWidthCompact, mediumCompact.tempWidth)

        val largeCompact = threeDayColumnWidths(compact = true, textScale = 2f)
        assertTrue(largeCompact.labelWidth >= 52.dp)
        assertTrue(largeCompact.tempWidth >= 60.dp)

        val large = threeDayColumnWidths(compact = false, textScale = 2f)
        assertTrue(large.labelWidth >= 56.dp)
        assertTrue(large.tempWidth >= 64.dp)

        for (width in listOf(320f, 393f, 840f)) {
            val compact = width < 360f
            for (scale in listOf(1f, 1.5f, 2f)) {
                val widths = threeDayColumnWidths(compact, scale)
                val conditionWidth = width.dp - LayoutTokens.pageHorizontalPadding * 2f -
                    widths.glyphSize - LayoutTokens.rowGap * 4f - widths.labelWidth - widths.tempWidth * 2f
                assertTrue(
                    "width=$width scale=$scale condition=$conditionWidth",
                    conditionWidth >= 48.dp,
                )
            }
        }
    }

    @Test
    fun manageCardPolicyAllowsFullRangeAtLargeText() {
        val regular = manageCardTextPolicy(1f)
        assertEquals(120.dp, regular.rightColumnMaxWidth)
        assertEquals(112.dp, regular.rangeMaxWidth)
        assertEquals(1, regular.rangeMaxLines)

        val medium = manageCardTextPolicy(1.5f)
        assertEquals(1, medium.rangeMaxLines)

        val large = manageCardTextPolicy(2f)
        assertTrue(large.rightColumnMaxWidth >= 136.dp)
        assertTrue(large.rangeMaxWidth >= 128.dp)
        assertEquals(2, large.rangeMaxLines)
    }

    @Test
    fun addCardPolicyWrapsLongTitleAndKeepsTwoColumnBudgetAt320() {
        val regular = addDestinationCardPolicy(1f)
        assertEquals(1, regular.titleMaxLines)
        assertEquals(16.dp, regular.horizontalPadding)
        assertEquals(LayoutTokens.itemGap, regular.gridHorizontalGap)

        val medium = addDestinationCardPolicy(1.5f)
        assertEquals(2, medium.titleMaxLines)
        assertEquals(16.dp, medium.horizontalPadding)
        assertEquals(LayoutTokens.itemGap, medium.gridHorizontalGap)

        val large = addDestinationCardPolicy(2f)
        assertEquals(2, large.titleMaxLines)
        assertEquals(12.dp, large.horizontalPadding)
        assertEquals(8.dp, large.gridHorizontalGap)

        val contentWidth = 320.dp - LayoutTokens.pageHorizontalPadding * 2f
        val columnWidth = (contentWidth - large.gridHorizontalGap) / 2f
        val textWidth = columnWidth - large.horizontalPadding * 2f
        assertTrue("textWidth=$textWidth", textWidth >= 110.dp)
    }
}
