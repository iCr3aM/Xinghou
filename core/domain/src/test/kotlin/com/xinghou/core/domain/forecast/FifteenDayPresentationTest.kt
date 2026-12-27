package com.xinghou.core.domain.forecast

import com.xinghou.core.model.BodyType
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.DayActual
import com.xinghou.core.model.EnvironmentPill
import com.xinghou.core.model.ForecastDay
import com.xinghou.core.model.PillKind
import com.xinghou.core.model.SceneKind
import com.xinghou.core.model.SceneSpec
import com.xinghou.core.model.TemperatureKind
import com.xinghou.core.model.WeatherGlyphKind
import com.xinghou.core.model.WindInfo
import com.xinghou.core.model.WindUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class FifteenDayPresentationTest {

    private fun body(yesterday: DayActual?): CelestialBody = CelestialBody(
        id = "earth_x",
        parentBodyId = "earth",
        parentNameZh = "地球",
        nameZh = "测试站",
        nameEn = "Test",
        bodyType = BodyType.PLANET,
        landable = true,
        primaryMetricLabel = "地表温度",
        temperatureKind = TemperatureKind.SURFACE,
        locationName = "测试站",
        condition = "晴",
        temperatureC = 20,
        highC = 24,
        lowC = 16,
        environmentPill = EnvironmentPill("", PillKind.WIND),
        scene = SceneSpec(SceneKind.EARTH_NIGHT_CLOUD, 0, 0, 0, 0, 0, 0, 0, 0),
        forecast = emptyList(),
        forecast15 = (0 until 15).map { i ->
            ForecastDay(
                label = when (i) { 0 -> "今天"; 1 -> "明天"; else -> "周${"一二三四五六日"[(i - 2) % 7]}" },
                dateText = "12/${(26 + i).toString().padStart(2, '0')}",
                condition = if (i == 0) "晴" else "高温 云层",
                glyph = WeatherGlyphKind.SUN,
                lowC = 10,
                highC = 20,
                nightCondition = if (i == 0) "晴 低温" else "高温 云层",
                nightGlyph = WeatherGlyphKind.MOON,
                highK = 293.15 + i,
                lowK = 283.15 + i,
                probability = if (i == 0) 35 else null,
                probabilityCalibrated = i == 0,
                wind = WindInfo(3.5, WindUnit.MPS, directionDeg = 180),
            )
        },
        hourly = emptyList(),
        details = emptyList(),
        advice = emptyList(),
        yesterday = yesterday,
    )

    @Test
    fun rowsWithYesterdayAreSixteenAndTodayIndexIsOne() {
        val yesterday = DayActual(
            dateText = "12/24",
            condition = "多云",
            glyph = WeatherGlyphKind.CLOUD,
            nightCondition = "晴",
            nightGlyph = WeatherGlyphKind.MOON,
            lowC = 5,
            highC = 12,
            lowK = 278.15,
            highK = 285.15,
        )
        val model = fifteenDayRowsFor(body(yesterday))
        assertEquals(16, model.rows.size)
        assertEquals(1, model.todayIndex)
        assertTrue(model.rows[0].isYesterday)
        assertEquals("昨天", model.rows[0].label)
        assertEquals("12/24", model.rows[0].dateText)
        assertEquals(278.15, model.rows[0].lowK!!, 0.001)
        assertEquals(285.15, model.rows[0].highK!!, 0.001)
        assertFalse(model.rows[1].isYesterday)
        assertEquals("今天", model.rows[1].label)
        assertEquals("晴", model.rows[1].condition)
        assertEquals("高温 云层", model.rows[2].condition)
    }

    @Test
    fun rowsWithoutYesterdayAreFifteenAndTodayIndexIsZero() {
        val model = fifteenDayRowsFor(body(null))
        assertEquals(15, model.rows.size)
        assertEquals(0, model.todayIndex)
        assertEquals("今天", model.rows[0].label)
        assertEquals("晴 低温", model.rows[0].nightCondition)
        assertEquals("低温", stripNightPrefix(model.rows[0].condition, model.rows[0].nightCondition))
        assertEquals(35, model.rows[0].probability)
        assertTrue(model.rows[0].probabilityCalibrated)
        assertEquals(180, model.rows[0].wind?.directionDeg)
        assertEquals(model.rows.size, model.rows.map { it.key }.distinct().size)
    }

    @Test
    fun stripNightPrefixOnlyRemovesDuplicateLeadingCondition() {
        assertEquals("低温", stripNightPrefix("晴", "晴 低温"))
        assertEquals("", stripNightPrefix("晴", "晴"))
        assertEquals("雷阵雨", stripNightPrefix("多云", "雷阵雨"))
    }

    @Test
    fun columnPolicyCoversAllWidthAndTextScaleBranches() {
        val regular = fifteenDayColumnPolicy(353f, 1f)
        assertEquals(8f, regular.gapDp, 0.001f)
        assertEquals(12f, regular.innerPaddingDp, 0.001f)
        assertEquals(4.2f, regular.targetVisibleColumns, 0.001f)
        assertEquals(124f, regular.curveStageHeightDp, 0.001f)
        assertTrue(regular.columnWidthDp >= 72f)

        val narrow = fifteenDayColumnPolicy(280f, 1f)
        assertEquals(3.2f, narrow.targetVisibleColumns, 0.001f)
        assertTrue(narrow.columnWidthDp >= 72f)
        assertEquals(12f, narrow.innerPaddingDp, 0.001f)

        val wide = fifteenDayColumnPolicy(600f, 1f)
        assertEquals(5.2f, wide.targetVisibleColumns, 0.001f)
        assertTrue(wide.columnWidthDp >= 72f)

        val large = fifteenDayColumnPolicy(353f, 2f)
        assertEquals(2.7f, large.targetVisibleColumns, 0.001f)
        assertTrue(large.targetVisibleColumns < 3f)
        assertTrue(large.columnWidthDp >= 132f)
        assertEquals(168f, large.curveStageHeightDp, 0.001f)
        assertEquals(12f, large.innerPaddingDp, 0.001f)

        val medium = fifteenDayColumnPolicy(353f, 1.5f)
        assertEquals(2.7f, medium.targetVisibleColumns, 0.001f)
        assertEquals(168f, medium.curveStageHeightDp, 0.001f)
        assertTrue(medium.columnWidthDp >= 132f)

        val nonlinear = fifteenDayColumnPolicy(280f, 1.6f)
        assertEquals(2.7f, nonlinear.targetVisibleColumns, 0.001f)
        assertEquals(132f, nonlinear.columnWidthDp, 0.001f)
        assertEquals(168f, nonlinear.curveStageHeightDp, 0.001f)

        val largeAt150 = fifteenDayColumnPolicy(353f, 1.35f)
        assertEquals(4.2f, largeAt150.targetVisibleColumns, 0.001f)
        assertEquals(104f, largeAt150.columnWidthDp, 0.001f)
        assertEquals(152f, largeAt150.curveStageHeightDp, 0.001f)
        assertEquals(12f, largeAt150.innerPaddingDp, 0.001f)
        assertEquals(8f, largeAt150.gapDp, 0.001f)

        for (scale in listOf(0.8f, 1f, 1.3f, 1.35f, 1.5f, 2f, 3f)) {
            for (width in listOf(240f, 280f, 353f, 420f, 600f)) {
                val p = fifteenDayColumnPolicy(width, scale)
                val expectedMin = when {
                    scale >= 1.5f -> 132f
                    scale >= 1.3f -> 104f
                    else -> 72f
                }
                assertTrue(p.innerPaddingDp >= 12f)
                assertTrue(p.columnWidthDp >= expectedMin)
                assertTrue(p.curveStageHeightDp in 124f..168f)
            }
        }
    }

    @Test
    fun curveLabelsSeparateIdenticalTemperaturesWithoutNaN() {
        val highs = listOf(300.0, 300.0, 300.0, 300.0)
        val lows = listOf(300.0, 300.0, 300.0, 300.0)
        val points = layoutCurveLabels(highs, lows, stageHeightPx = 400f, labelGapPx = 40f)
        assertEquals(4, points.size)
        for (p in points) {
            assertTrue(p.highLabelY.isFinite() && p.lowLabelY.isFinite())
            assertTrue(p.lineHighY.isFinite() && p.lineLowY.isFinite())
            assertTrue(p.lowLabelY - p.highLabelY >= 39.5f)
            for (y in listOf(p.highLabelY, p.lowLabelY, p.lineHighY, p.lineLowY)) {
                assertTrue("y=$y", y in 0f..400f)
            }
            assertEquals(p.lineHighY, p.lineLowY, 0.001f)
        }
    }

    @Test
    fun curveLabelsStayClearOfOwnLinesAndInsideStage() {
        val highs = listOf(1200.0, 80.0, 900.0, 300.0, 300.0)
        val lows = listOf(50.0, 60.0, 40.0, 299.0, 290.0)
        val stage = 400f
        val gap = 40f
        val half = gap / 2f
        val points = layoutCurveLabels(highs, lows, stage, gap)
        assertEquals(highs.size, points.size)
        for (p in points) {
            assertTrue("高温标签中心应在曲线上方至少半字高", p.lineHighY - p.highLabelY >= half - 0.01f)
            assertTrue("低温标签中心应在曲线下方至少半字高", p.lowLabelY - p.lineLowY >= half - 0.01f)
            assertTrue("高低温标签不重叠", p.lowLabelY - p.highLabelY >= gap - 0.01f)
            assertTrue("高温标签完整落在舞台内", p.highLabelY - half >= -0.01f && p.highLabelY + half <= stage + 0.01f)
            assertTrue("低温标签完整落在舞台内", p.lowLabelY - half >= -0.01f && p.lowLabelY + half <= stage + 0.01f)
        }
    }

    @Test
    fun curveLabelsAdaptVerticalPaddingForLargeLabelHeight() {
        val stage = 168f
        val gap = 40f
        val half = gap / 2f
        val points = layoutCurveLabels(
            highValuesK = listOf(310.0, 300.0, 295.0),
            lowValuesK = listOf(280.0, 270.0, 265.0),
            stageHeightPx = stage,
            labelGapPx = gap,
        )
        assertEquals(3, points.size)
        for (p in points) {
            assertTrue("高温标签应在自身曲线上方", p.highLabelY <= p.lineHighY - half + 0.01f)
            assertTrue("低温标签应在自身曲线下方", p.lowLabelY >= p.lineLowY + half - 0.01f)
            assertTrue("高温标签完整落在舞台内", p.highLabelY - half >= -0.01f && p.highLabelY + half <= stage + 0.01f)
            assertTrue("低温标签完整落在舞台内", p.lowLabelY - half >= -0.01f && p.lowLabelY + half <= stage + 0.01f)
            assertTrue("高低温标签不重叠", p.lowLabelY - p.highLabelY >= gap - 0.01f)
        }
    }

    @Test
    fun columnPolicyWidensForLargeTextToKeepWindOnOneLine() {
        val largeNarrow = fifteenDayColumnPolicy(280f, 1.6f)
        assertTrue(largeNarrow.columnWidthDp >= 132f)
        assertEquals(8f, largeNarrow.gapDp, 0.001f)
        assertEquals(12f, largeNarrow.innerPaddingDp, 0.001f)
        assertEquals(168f, largeNarrow.curveStageHeightDp, 0.001f)
        val mediumNarrow = fifteenDayColumnPolicy(280f, 1.3f)
        assertTrue(mediumNarrow.columnWidthDp >= 104f)
        assertTrue(mediumNarrow.columnWidthDp - mediumNarrow.innerPaddingDp * 2f >= 80f)
        assertEquals(124f, mediumNarrow.curveStageHeightDp, 0.001f)
        assertTrue(mediumNarrow.columnWidthDp < largeNarrow.columnWidthDp)
        val midNarrow = fifteenDayColumnPolicy(280f, 1.35f)
        assertTrue(midNarrow.columnWidthDp >= 104f)
        assertEquals(152f, midNarrow.curveStageHeightDp, 0.001f)
    }

    @Test
    fun curveLabelsHandleTinyDeltaAndExtremeSpan() {
        val tiny = layoutCurveLabels(
            highValuesK = listOf(300.0, 300.01, 300.0),
            lowValuesK = listOf(299.99, 299.99, 300.0),
            stageHeightPx = 400f,
            labelGapPx = 40f,
        )
        for (p in tiny) {
            assertTrue(p.lowLabelY - p.highLabelY >= 39.5f)
            assertTrue(p.highLabelY in 0f..400f && p.lowLabelY in 0f..400f)
            assertTrue(p.lineHighY <= p.lineLowY)
        }

        val extreme = layoutCurveLabels(
            highValuesK = listOf(1200.0, 80.0, 900.0),
            lowValuesK = listOf(50.0, 60.0, 40.0),
            stageHeightPx = 400f,
            labelGapPx = 40f,
        )
        for (p in extreme) {
            assertTrue(p.lowLabelY - p.highLabelY >= 39.5f)
            for (y in listOf(p.highLabelY, p.lowLabelY, p.lineHighY, p.lineLowY)) {
                assertTrue("y=$y", y in 0f..400f)
            }
            assertTrue(p.lineHighY <= p.lineLowY)
        }
        assertTrue(abs(extreme[0].lineHighY - 56f) < 1f)
        assertTrue(abs(extreme[2].lineLowY - 344f) < 1f)
        assertEquals(0, layoutCurveLabels(emptyList(), emptyList(), 400f, 40f).size)
    }

    @Test
    fun edgeExtrapolationUsesAdjacentSlopeAndHandlesZeroWidth() {
        assertEquals(25f, extrapolateSeriesEdgeY(10f, 20f, 1f, 0f, -0.5f), 0.001f)
        assertEquals(15f, extrapolateSeriesEdgeY(10f, 20f, 1f, 0f, 0.5f), 0.001f)
        assertEquals(20f, extrapolateSeriesEdgeY(10f, 20f, 0f, 0f, -0.5f), 0.001f)
    }

    @Test
    fun visibleDayRangeFollowsColumnCentersAcrossScroll() {
        // 16 列，列宽 80、间距 8 → step 88；视口 353
        val initial = visibleDayColumnRange(16, 88f, 80f, 0f, 353f)
        assertEquals(0, initial.first)
        assertEquals(3, initial.last)
        // 滚动 300：第 2 列中心 88+40-300=-172 不可见，第 3 列中心 -84 不可见，第 4 列中心 4 可见
        val scrolled = visibleDayColumnRange(16, 88f, 80f, 300f, 353f)
        assertEquals(3, scrolled.first)
        assertEquals(6, scrolled.last)
        // 12 列内容宽 12*88-8=1048，最大滚动 695：末列中心 12*88-40-695=321 可见
        val end = visibleDayColumnRange(12, 88f, 80f, 695f, 353f)
        assertEquals(8, end.first)
        assertEquals(11, end.last)
        // 越界滚动仍收敛到合法闭区间
        val clamped = visibleDayColumnRange(4, 88f, 80f, 9999f, 353f)
        assertTrue(clamped.first in 0..3)
        assertTrue(clamped.last in clamped.first..3)
        assertEquals(VisibleDayRange(0, -1), visibleDayColumnRange(0, 88f, 80f, 0f, 353f))
    }

    @Test
    fun shortScreenCapsCurveStageWhileKeepingColumnWidthPolicy() {
        val normal = fifteenDayColumnPolicy(353f, 1.0f)
        val short = fifteenDayColumnPolicy(353f, 1.0f, shortScreen = true)
        assertEquals(124f, normal.curveStageHeightDp)
        assertEquals(52f, short.curveStageHeightDp)
        assertEquals(normal.columnWidthDp, short.columnWidthDp)
        assertEquals(124f, fifteenDayColumnPolicy(353f, 1.0f, shortScreen = false).curveStageHeightDp)
        // 大字号档短屏同样封顶 52dp，不抬高列宽
        assertEquals(52f, fifteenDayColumnPolicy(353f, 2.0f, shortScreen = true).curveStageHeightDp)
        assertEquals(132f, fifteenDayColumnPolicy(353f, 2.0f, shortScreen = true).columnWidthDp)
    }
}
