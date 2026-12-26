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

        val mediumCompact = threeDayColumnWidths(compact = true, textScale = 1.3f)
        assertEquals(ComponentTokens.ThreeDay.labelWidthCompact, mediumCompact.labelWidth)
        assertEquals(ComponentTokens.ThreeDay.tempWidthCompact, mediumCompact.tempWidth)

        val largeCompact = threeDayColumnWidths(compact = true, textScale = 1.6f)
        assertTrue(largeCompact.labelWidth >= 52.dp)
        assertTrue(largeCompact.tempWidth >= 60.dp)
        assertEquals(largeCompact, threeDayColumnWidths(compact = true, textScale = 1.5f))

        val large = threeDayColumnWidths(compact = false, textScale = 1.6f)
        assertTrue(large.labelWidth >= 56.dp)
        assertTrue(large.tempWidth >= 64.dp)

        val largeAtTwo = threeDayColumnWidths(compact = true, textScale = 2f)
        assertEquals(largeCompact, largeAtTwo)

        for (width in listOf(320f, 393f, 840f)) {
            val compact = width < 360f
            for (scale in listOf(1f, 1.3f, 1.5f, 1.6f, 2f)) {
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

        val medium = manageCardTextPolicy(1.3f)
        assertEquals(1, medium.rangeMaxLines)

        val large = manageCardTextPolicy(1.6f)
        assertTrue(large.rightColumnMaxWidth >= 136.dp)
        assertTrue(large.rangeMaxWidth >= 128.dp)
        assertEquals(2, large.rangeMaxLines)

        assertEquals(large, manageCardTextPolicy(1.5f))
        assertEquals(large, manageCardTextPolicy(2f))
    }

    @Test
    fun addCardPolicyWrapsLongTitleAndKeepsTwoColumnBudgetAt320() {
        val regular = addDestinationCardPolicy(1f)
        assertEquals(1, regular.titleMaxLines)
        assertEquals(16.dp, regular.horizontalPadding)
        assertEquals(LayoutTokens.itemGap, regular.gridHorizontalGap)

        val medium = addDestinationCardPolicy(1.3f)
        assertEquals(1, medium.titleMinLines)
        assertEquals(1, medium.titleMaxLines)
        assertEquals(16.dp, medium.horizontalPadding)
        assertEquals(LayoutTokens.itemGap, medium.gridHorizontalGap)

        val large = addDestinationCardPolicy(1.6f)
        assertEquals(2, large.titleMinLines)
        assertEquals(2, large.titleMaxLines)
        assertEquals(12.dp, large.horizontalPadding)
        assertEquals(8.dp, large.gridHorizontalGap)

        assertEquals(large, addDestinationCardPolicy(1.5f))
        assertEquals(large, addDestinationCardPolicy(2f))

        val contentWidth = 320.dp - LayoutTokens.pageHorizontalPadding * 2f
        val columnWidth = (contentWidth - large.gridHorizontalGap) / 2f
        val textWidth = columnWidth - large.horizontalPadding * 2f
        assertTrue("textWidth=$textWidth", textWidth >= 110.dp)
    }

    @Test
    fun instrumentPolicyKeepsTitleRowsEqualAndValueCompleteAtLargeText() {
        val regular = instrumentTextPolicy(1f)
        assertEquals(1, regular.titleMinLines)
        assertEquals(2, regular.titleMaxLines)
        assertEquals(1, regular.valueMaxLines)

        val medium = instrumentTextPolicy(1.3f)
        assertEquals(1, medium.titleMinLines)
        assertEquals(1, medium.valueMaxLines)

        val large = instrumentTextPolicy(1.6f)
        assertEquals(2, large.titleMinLines)
        assertEquals(2, large.titleMaxLines)
        assertEquals(2, large.valueMaxLines)

        assertEquals(large, instrumentTextPolicy(1.5f))
        assertEquals(large, instrumentTextPolicy(2f))
    }

    @Test
    fun heroHeightPoliciesKeepStatusRowSpaceAt320LargeText() {
        // 320dp+200% 时窄屏 Hero 抬高，避免温度与状态行互相挤压
        assertEquals(280.dp, heroMinHeightDp(compact = true, landscape = false, textScale = 1.6f))
        assertEquals(220.dp, heroMinHeightDp(compact = true, landscape = false, textScale = 1.3f))
        assertEquals(220.dp, heroMinHeightDp(compact = false, landscape = false, textScale = 1.6f))
        assertEquals(220.dp, heroMinHeightDp(compact = false, landscape = false, textScale = 2f))
        assertEquals(240.dp, heroMinHeightDp(compact = false, landscape = true, textScale = 1.6f))
        assertEquals(176.dp, heroMinHeightDp(compact = false, landscape = true, textScale = 1.0f))

        // 温度字身高度按剩余区域收口：70dp 区域最多约 53.2dp 字身，0dp 回退为 0
        assertEquals(53.2f, heroTemperatureFontHeightDp(70f), 0.01f)
        assertEquals(77.52f, heroTemperatureFontHeightDp(102f), 0.01f)
        assertEquals(0f, heroTemperatureFontHeightDp(0f), 0.001f)
        assertTrue(heroTemperatureFontHeightDp(70f) < 78f)
    }

    @Test
    fun landscapeHeroHeightCovers2340x1080LargeTextWithoutChangingNormal() {
        // 2340×1080@440：screenHeightDp≈392
        val normal = heroHeightDp(
            screenHeightDp = 392f,
            compact = false,
            wide = true,
            landscape = true,
            textScale = 1.0f,
        )
        assertEquals(176f, normal.value, 0.01f)
        val normalWithInset = heroHeightDp(
            screenHeightDp = 392f,
            compact = false,
            wide = true,
            landscape = true,
            textScale = 1.0f,
            statusBarInsetDp = 24f,
        )
        assertEquals(200f, normalWithInset.value, 0.01f)

        for (scale in listOf(1.6f, 2.0f)) {
            val large = heroHeightDp(
                screenHeightDp = 392f,
                compact = false,
                wide = true,
                landscape = true,
                textScale = scale,
            )
            assertEquals("scale=$scale", 240f, large.value, 0.01f)
            val largeWithInset = heroHeightDp(
                screenHeightDp = 392f,
                compact = false,
                wide = true,
                landscape = true,
                textScale = scale,
                statusBarInsetDp = 24f,
            )
            assertEquals("scale=$scale", 264f, largeWithInset.value, 0.01f)
        }
        // 竖屏窄屏 320dp+200% 仍为 280dp
        val compactLarge = heroHeightDp(
            screenHeightDp = 693f,
            compact = true,
            wide = false,
            landscape = false,
            textScale = 1.6f,
        )
        assertEquals(280f, compactLarge.value, 0.01f)
    }
}
