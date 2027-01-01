package com.xinghou.weather

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import com.xinghou.core.designsystem.component.AdviceGlyph
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.xinghou.core.designsystem.component.LocalGlyphMotionPaused
import com.xinghou.core.designsystem.component.glyphPhaseOffset
import com.xinghou.core.designsystem.component.rememberGlyphPhaseSource
import com.xinghou.core.designsystem.theme.XinghouTheme
import com.xinghou.core.domain.destinations.SavedDestinations
import com.xinghou.core.domain.repository.SettingsRepository
import com.xinghou.core.domain.repository.WeatherRepository
import com.xinghou.core.model.AdviceIcon
import com.xinghou.core.model.AlertSeverity
import com.xinghou.core.model.BodyType
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.DayActual
import com.xinghou.core.model.DetailMetric
import com.xinghou.core.model.EnvironmentPill
import com.xinghou.core.model.ForecastDay
import com.xinghou.core.model.HazardKind
import com.xinghou.core.model.HourlyPoint
import com.xinghou.core.model.LifeAdvice
import com.xinghou.core.model.PillKind
import com.xinghou.core.model.SceneKind
import com.xinghou.core.model.SceneSpec
import com.xinghou.core.model.TemperatureKind
import com.xinghou.core.model.TemperatureUnit
import com.xinghou.core.model.WeatherAlert
import com.xinghou.core.model.WeatherGlyphKind
import com.xinghou.core.weatherscene.FramePlanner
import com.xinghou.core.weatherscene.QualityTier
import com.xinghou.core.weatherscene.WeatherSceneAdapter
import com.xinghou.core.weatherscene.WeatherSceneRuntime
import com.xinghou.core.weatherscene.WeatherSceneSessionHolder
import com.xinghou.feature.locations.LocationsRoute
import com.xinghou.feature.settings.SettingsRoute
import com.xinghou.feature.weather.HomeRoute
import com.xinghou.feature.weather.sheet.FifteenDaySheet
import kotlin.math.abs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class XinghouUiBehaviorTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    // ---- 测试内数据与仓库替身：状态用 MutableStateFlow，行为复用真实 domain 规则 ----

    private class FakeWeatherRepository(
        initialBodies: List<CelestialBody>,
        initialSelectedId: String?,
        initialSavedIds: List<String>,
    ) : WeatherRepository {
        val bodiesFlow = MutableStateFlow(initialBodies)
        val selectedFlow = MutableStateFlow(initialBodies.firstOrNull { it.id == initialSelectedId })
        val savedIdsFlow = MutableStateFlow(initialSavedIds)
        val selectCalls = mutableListOf<String>()
        val addCalls = mutableListOf<String>()
        val removeCalls = mutableListOf<String>()
        var resetCalls = 0
        var holdSelection = false

        override fun observeBodies(): Flow<List<CelestialBody>> = bodiesFlow
        override fun observeSelectedBody(): Flow<CelestialBody?> = selectedFlow
        override fun observeSavedBodyIds(): Flow<List<String>> = savedIdsFlow

        override suspend fun selectBody(bodyId: String) {
            selectCalls += bodyId
            if (holdSelection) return
            bodiesFlow.value.firstOrNull { it.id == bodyId }?.let { selectedFlow.value = it }
        }

        override suspend fun addSavedBody(bodyId: String) {
            addCalls += bodyId
            val available = bodiesFlow.value.map { it.id }.toSet()
            val updated = SavedDestinations.add(savedIdsFlow.value, available, bodyId)
            if (updated != savedIdsFlow.value) savedIdsFlow.value = updated
        }

        override suspend fun removeSavedBody(bodyId: String) {
            removeCalls += bodyId
            val current = savedIdsFlow.value
            val updated = SavedDestinations.remove(current, bodyId)
            if (updated == current) return
            savedIdsFlow.value = updated
            if (selectedFlow.value?.id == bodyId) {
                val neighbor = SavedDestinations.neighborAfterRemoval(current, bodyId, bodyId)
                    ?: updated.firstOrNull()
                    ?: return
                selectedFlow.value = bodiesFlow.value.firstOrNull { it.id == neighbor }
            }
        }

        override suspend fun resetSavedBodies() {
            resetCalls += 1
            val available = bodiesFlow.value.map { it.id }.toSet()
            val defaults = SavedDestinations.normalize(null, available)
            if (defaults.isEmpty()) return
            savedIdsFlow.value = defaults
            selectedFlow.value = bodiesFlow.value.firstOrNull { it.id == defaults.first() }
        }

        override fun computeBodyWeather(bodyId: String, epochMillis: Long): CelestialBody? =
            bodiesFlow.value.firstOrNull { it.id == bodyId }

        override suspend fun refreshEarth(): Result<Unit> = Result.success(Unit)
    }

    private class FakeSettingsRepository(initial: TemperatureUnit = TemperatureUnit.CELSIUS) : SettingsRepository {
        val unitFlow = MutableStateFlow(initial)
        val persisted = mutableListOf<TemperatureUnit>()
        private val remindersFlow = MutableStateFlow(false)

        override fun observeTemperatureUnit(): Flow<TemperatureUnit> = unitFlow

        override suspend fun setTemperatureUnit(unit: TemperatureUnit) {
            unitFlow.value = unit
            persisted += unit
        }

        override fun observeAlertRemindersEnabled(): Flow<Boolean> = remindersFlow

        override suspend fun setAlertRemindersEnabled(enabled: Boolean) {
            remindersFlow.value = enabled
        }

        override fun alertRemindersEnabledNow(): Boolean = remindersFlow.value
    }

    private fun forecastDay(
        label: String,
        date: String,
        condition: String,
        glyph: WeatherGlyphKind,
        high: Int,
        low: Int,
    ): ForecastDay = ForecastDay(
        label = label,
        dateText = date,
        condition = condition,
        glyph = glyph,
        lowC = low,
        highC = high,
        nightCondition = condition,
        nightGlyph = glyph,
    )

    private fun forecast15(): List<ForecastDay> {
        val labels = listOf(
            "今天", "明天", "周日", "周一", "周二", "周三", "周四", "周五",
            "周六", "周日", "周一", "周二", "周三", "周四", "周五",
        )
        val dates = listOf(
            "12/25", "12/26", "12/27", "12/28", "12/29", "12/30", "12/31", "01/01",
            "01/02", "01/03", "01/04", "01/05", "01/06", "01/07", "01/08",
        )
        val conditions = listOf("晴", "多云", "小雨") + List(12) { "晴" }
        val glyphs = listOf(WeatherGlyphKind.SUN, WeatherGlyphKind.CLOUD, WeatherGlyphKind.RAIN) +
            List(12) { WeatherGlyphKind.SUN }
        return labels.indices.map { i ->
            val high = when (i) {
                0 -> 18
                1 -> 12
                2 -> 16
                else -> 14 - (i - 3)
            }
            val low = when (i) {
                0 -> 6
                1 -> 2
                2 -> 8
                else -> high - 6
            }
            forecastDay(labels[i], dates[i], conditions[i], glyphs[i], high, low)
        }
    }

    private fun hourlyPoints(): List<HourlyPoint> = (0..24).map { i ->
        val label = when (i) {
            0 -> "12时"
            1 -> "现在"
            else -> "${(i + 11) % 24}时"
        }
        HourlyPoint(timeLabel = label, temperatureC = 8 + i, glyph = WeatherGlyphKind.SUN)
    }

    private fun adviceList(): List<LifeAdvice> = listOf(
        LifeAdvice("防护", "coat", AdviceIcon.SUIT, "昼夜温差大，请分层穿衣", "外层防风，内层保暖"),
        LifeAdvice("防晒", "sun", AdviceIcon.SUN, "户外光线强", "戴帽与墨镜"),
        LifeAdvice("出行", "wind", AdviceIcon.WIND, "风速偏大", "收好随身轻物"),
        LifeAdvice("补水", "dot", AdviceIcon.WATER, "空气干燥", "少量多次饮水"),
        LifeAdvice("活动", "dot", AdviceIcon.PULSE, "气温适中", "适合短时散步"),
        LifeAdvice("联络", "dot", AdviceIcon.SIGNAL, "行程较长", "提前告知同行者"),
    )

    private fun testBody(
        id: String,
        name: String,
        alerts: List<WeatherAlert> = emptyList(),
    ): CelestialBody {
        val days = forecast15()
        return CelestialBody(
            id = id,
            nameZh = name,
            nameEn = "TestBody",
            bodyType = BodyType.PLANET,
            landable = true,
            primaryMetricLabel = "地表温度",
            temperatureKind = TemperatureKind.SURFACE,
            locationName = "观测点",
            condition = "晴",
            temperatureC = 12,
            highC = 18,
            lowC = 6,
            environmentPill = EnvironmentPill("风速 2.2 m/s", PillKind.WIND),
            scene = SceneSpec(
                kind = SceneKind.MARS_TWILIGHT,
                topColor = 0xFF2A1A12,
                midColor = 0xFF3A2418,
                bottomColor = 0xFF120C08,
                contentTopColor = 0xFFF5F7FA,
                contentBottomColor = 0xFFB0B8C6,
                accentStartColor = 0xFFF2A05C,
                accentMidColor = 0xFFF2A05C,
                accentEndColor = 0xFFD98A4A,
            ),
            forecast = days.take(3),
            forecast15 = days,
            hourly = hourlyPoints(),
            details = listOf(
                DetailMetric("日照与周期", "约 24 小时 39 分", "太阳日"),
                DetailMetric("气压", "6 hPa", "参考气压"),
                DetailMetric("天气现象", "晴", "能见度良好"),
                DetailMetric("辐射与紫外线", "UV 强", "注意遮蔽"),
            ),
            advice = adviceList(),
            yesterday = DayActual(
                dateText = "12/24",
                condition = "晴",
                glyph = WeatherGlyphKind.SUN,
                nightCondition = "晴",
                nightGlyph = WeatherGlyphKind.SUN,
                lowC = 4,
                highC = 14,
            ),
            alerts = alerts,
        )
    }

    private fun activeAlert(id: String, title: String): WeatherAlert = WeatherAlert(
        id = id,
        dedupeKey = id,
        title = title,
        severity = AlertSeverity.WARN,
        updatedAtMillis = 1_766_600_000_000L,
        body = "$title 正文",
        action = "减少户外停留",
        kind = HazardKind.WARNING,
        persistent = false,
    )

    private fun persistentAlert(id: String, title: String): WeatherAlert = WeatherAlert(
        id = id,
        dedupeKey = id,
        title = title,
        severity = AlertSeverity.INFO,
        updatedAtMillis = 1_766_600_000_000L,
        body = "$title 正文",
        kind = HazardKind.WATCH,
        persistent = true,
    )

    // ---- 测量辅助 ----

    private fun DpRect.centerX(): Float = (left.value + right.value) / 2f

    private fun SemanticsNodeInteraction.textValue(): String =
        fetchSemanticsNode().config[SemanticsProperties.Text].joinToString("") { it.text }

    private fun SemanticsNodeInteraction.assertMinTouchTarget(label: String) {
        val bounds = getUnclippedBoundsInRoot()
        val width = (bounds.right - bounds.left).value
        val height = (bounds.bottom - bounds.top).value
        assertTrue("$label 宽度不足 48dp：$width", width >= 47.5f)
        assertTrue("$label 高度不足 48dp：$height", height >= 47.5f)
    }

    private fun composeHome(
        repo: FakeWeatherRepository,
        settings: FakeSettingsRepository,
        onOpenSettings: () -> Unit = {},
    ) {
        rule.setContent {
            XinghouTheme(motionEnabled = false) {
                HomeRoute(
                    weatherRepository = repo,
                    settingsRepository = settings,
                    onOpenManage = {},
                    onOpenAdd = {},
                    onOpenSettings = onOpenSettings,
                )
            }
        }
        rule.waitForIdle()
    }

    @Test
    fun eachAdviceGlyphHasDistinctTwoToneInkInsideTheGrid() {
        val background = 0xff151922.toInt()
        rule.setContent {
            Column(Modifier.background(Color(background))) {
                AdviceIcon.entries.chunked(4).forEach { row ->
                    Row {
                        row.forEach { icon ->
                            AdviceGlyph(icon, Modifier.padding(8.dp).size(28.dp).testTag("advice_$icon"))
                        }
                    }
                }
            }
        }
        val signatures = mutableSetOf<Int>()
        for (icon in AdviceIcon.entries) {
            val bitmap = rule.onNodeWithTag("advice_$icon").captureToImage().asAndroidBitmap()
            val w = bitmap.width
            val pixels = IntArray(w * bitmap.height)
            bitmap.getPixels(pixels, 0, w, 0, 0, w, bitmap.height)
            fun channel(p: Int, shift: Int) = (p ushr shift) and 255
            assertTrue("$icon 主轮廓", pixels.count { channel(it, 8) > 100 } > pixels.size / 16)
            assertTrue("$icon 重点色", pixels.count { abs(channel(it, 16) - channel(it, 0)) > 32 } > pixels.size / 100)
            assertTrue("$icon 触边", pixels.indices.none {
                (it % w == 0 || it % w == w - 1 || it < w || it >= pixels.size - w) && pixels[it] != background
            })
            assertTrue("$icon 与其他建议重复", signatures.add(pixels.contentHashCode()))
        }
    }

    @Test
    fun lifeAdviceTilesAndSheetColumnsAreCentered() {
        val body = testBody("mars_029", "火星")
        val repo = FakeWeatherRepository(listOf(body), "mars_029", listOf("mars_029"))
        val settings = FakeSettingsRepository()
        composeHome(repo, settings)

        rule.onNodeWithTag("home_list").performScrollToNode(hasText("生活建议"))
        rule.waitForIdle()

        val header = rule.onNodeWithText("生活建议").getUnclippedBoundsInRoot()
        assertTrue(
            "区块标题左边缘应等于 20dp 页边距，实测 ${header.left}",
            abs(header.left.value - 20f) <= 1.5f,
        )

        for (i in 0 until 3) {
            val tile = rule.onNodeWithTag("advice_tile_$i").getUnclippedBoundsInRoot()
            val label = rule.onNodeWithTag("advice_label_$i", useUnmergedTree = true).getUnclippedBoundsInRoot()
            assertTrue(
                "建议 tile $i 文字中心应居中，偏差 ${abs(tile.centerX() - label.centerX())}dp",
                abs(tile.centerX() - label.centerX()) <= 2f,
            )
            assertTrue("建议 tile $i 文字应位于格子内", label.left >= tile.left && label.right <= tile.right)
        }

        rule.onNodeWithTag("advice_tile_0").performClick()
        rule.waitForIdle()

        for (i in 0 until 3) {
            val column = rule.onNodeWithTag("life_day_col_$i", useUnmergedTree = true).getUnclippedBoundsInRoot()
            val label = rule.onNodeWithTag("life_day_label_$i", useUnmergedTree = true).getUnclippedBoundsInRoot()
            assertTrue(
                "Sheet 第 $i 列文字中心应居中，偏差 ${abs(column.centerX() - label.centerX())}dp",
                abs(column.centerX() - label.centerX()) <= 2f,
            )
            rule.onNodeWithTag("life_day_icon_$i", useUnmergedTree = true).assertExists()
        }
        rule.onAllNodesWithTag("life_day_advice_0", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun forecastGlyphsLeaveFramesForGesturesWithoutResettingPhase() {
        rule.mainClock.autoAdvance = false
        val scrolling = mutableStateOf(false)
        lateinit var phase: () -> Float
        rule.setContent { phase = rememberGlyphPhaseSource(16_000, enabled = true, hold = { scrolling.value }) }
        rule.mainClock.advanceTimeBy(96)
        var changes = 0
        var previous = phase()
        repeat(60) {
            rule.mainClock.advanceTimeByFrame()
            if (previous != phase()) changes++
            previous = phase()
        }
        assertTrue("装饰相位不必每帧重绘：$changes", changes in 14..31)
        assertTrue("节流不能拖慢周期：$previous", previous in 0.055f..0.071f)
        rule.runOnUiThread { scrolling.value = true }
        rule.mainClock.advanceTimeBy(320)
        assertEquals(previous, phase(), 0f)
        rule.runOnUiThread { scrolling.value = false }
        rule.mainClock.advanceTimeBy(96)
        assertTrue("恢复既不跳回零也不追赶", phase() > previous && phase() - previous < 0.009f)
    }

    @Test
    fun glyphStaggerDoesNotRestartWhenTheClockWraps() {
        rule.mainClock.autoAdvance = false
        lateinit var phase: () -> Float
        rule.setContent { phase = rememberGlyphPhaseSource(1_000) }
        rule.mainClock.advanceTimeBy(256)
        var previous = glyphPhaseOffset(phase(), 5)
        var cycles = 0
        repeat(192) {
            rule.mainClock.advanceTimeByFrame()
            val current = glyphPhaseOffset(phase(), 5)
            val step = (current - previous + 1f) % 1f
            assertTrue("循环边界必须保持错峰：$previous → $current", step <= 0.081f)
            if (current < previous) cycles++
            previous = current
        }
        assertTrue("应跨越至少两个完整周期", cycles >= 2)
    }

    @Test
    fun sheetTitleFollowsTheFingerAndShortDragSpringsBack() {
        val body = testBody("mars_029", "火星")
        var dismissals = 0
        rule.setContent {
            XinghouTheme(motionEnabled = true) {
                CompositionLocalProvider(LocalGlyphMotionPaused provides true) {
                    FifteenDaySheet(body, onDismiss = { dismissals++ })
                }
            }
        }
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        val title = rule.onNodeWithText("15 日预报", useUnmergedTree = true)
        fun y() = title.getUnclippedBoundsInRoot().top.value
        val top = y()
        title.performTouchInput {
            down(center)
            moveBy(Offset(0f, 24.dp.toPx()), 75)
            moveBy(Offset(0f, 36.dp.toPx()), 75)
        }
        rule.mainClock.advanceTimeBy(32)
        assertTrue("标题也应可下拉：$top -> ${y()}", y() - top in 40f..61f)
        title.performTouchInput { up() }
        rule.mainClock.advanceTimeBy(360)
        assertEquals(top, y(), 0.8f)
        assertEquals(0, dismissals)
        title.performTouchInput { swipe(center, center + Offset(0f, 136.dp.toPx()), 240) }
        rule.mainClock.advanceTimeBy(1200)
        rule.runOnIdle { assertEquals(1, dismissals) }
    }

    @Test
    fun reducedMotionKeepsTheFirstColumnAnchoredDuringOverdrag() {
        val body = testBody("mars_029", "火星")
        rule.setContent { XinghouTheme(motionEnabled = false) { FifteenDaySheet(body, onDismiss = {}) } }
        val column = rule.onNodeWithTag("fifteen_day_col_0")
        val origin = column.getUnclippedBoundsInRoot().left.value
        val row = rule.onNodeWithContentDescription("15 日预报横向日列，横向滑动查看")
        row.performTouchInput {
            down(Offset(width * 0.1f, height * 0.5f))
            moveTo(Offset(width * 0.9f, height * 0.5f), 140)
        }
        assertEquals(origin, column.getUnclippedBoundsInRoot().left.value, 0.1f)
        row.performTouchInput { up() }
    }

    @Test
    fun forecastEdgesResistThenReturnWithoutMovingTheRestingColumn() {
        val body = testBody("mars_029", "火星")
        rule.setContent {
            XinghouTheme(motionEnabled = true) {
                CompositionLocalProvider(LocalGlyphMotionPaused provides true) {
                    FifteenDaySheet(body, onDismiss = {})
                }
            }
        }
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        val row = rule.onNodeWithContentDescription("15 日预报横向日列，横向滑动查看")
        fun edge(index: Int, sign: Int) {
            val column = rule.onNodeWithTag("fifteen_day_col_$index")
            fun x() = column.getUnclippedBoundsInRoot().left.value
            val start = x()
            row.performTouchInput {
                down(Offset(width * (0.5f - sign * 0.42f), height * 0.5f))
                moveTo(Offset(width * 0.5f, height * 0.5f), 110)
                moveTo(Offset(width * (0.5f + sign * 0.42f), height * 0.5f), 110)
            }
            rule.mainClock.advanceTimeBy(48)
            val held = (x() - start) * sign
            row.performTouchInput { up() }
            rule.mainClock.advanceTimeBy(224)
            assertTrue("边界应有短阻尼而非拉长整表：$held dp", held in 2f..18.1f)
            assertEquals("松手后应迅速回到真实数据端点", start, x(), 0.8f)
        }
        edge(0, 1)
        val first = rule.onNodeWithTag("fifteen_day_col_0")
        val origin = first.getUnclippedBoundsInRoot().left.value
        // 大幅拉到极限后只回拖一小段，应该已经可以滚入下一列，不能要求原路拖回。
        row.performTouchInput {
            down(Offset(width * 0.08f, height * 0.5f))
            moveTo(Offset(width * 0.90f, height * 0.5f), 170)
            moveTo(Offset(width * 0.79f, height * 0.5f), 80)
        }
        rule.mainClock.advanceTimeBy(48)
        assertTrue("反拖不应有空行程", first.getUnclippedBoundsInRoot().left.value < origin)
        row.performTouchInput { up() }
        rule.mainClock.autoAdvance = true
        row.performScrollToIndex(15)
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        rule.mainClock.advanceTimeBy(100)
        edge(15, -1)
        rule.onNodeWithContentDescription("回到今天").performClick()
        rule.mainClock.advanceTimeBy(1800)
        rule.onNodeWithTag("today_fifteen_capsule").assertIsDisplayed()
    }

    @Test
    fun fifteenDayHorizontalColumnsCapsulePaddingAndSelectionDetail() {
        val body = testBody("mars_029", "火星")
        val repo = FakeWeatherRepository(listOf(body), "mars_029", listOf("mars_029"))
        val settings = FakeSettingsRepository()
        composeHome(repo, settings)

        rule.onNodeWithContentDescription("15 日预报").performClick()
        rule.waitForIdle()

        rule.onNodeWithContentDescription("15 日预报横向日列，横向滑动查看").assertExists()
        rule.onAllNodesWithTag("day_row_item").assertCountEquals(0)

        val first = rule.onNodeWithTag("fifteen_day_col_0").getUnclippedBoundsInRoot()
        val third = rule.onNodeWithTag("fifteen_day_col_2").getUnclippedBoundsInRoot()
        assertTrue("日列应横向排列", third.left > first.left && abs(first.top.value - third.top.value) <= 1f)

        val capsule = rule.onNodeWithTag("today_fifteen_capsule").getUnclippedBoundsInRoot()
        val content = rule.onNodeWithTag("today_fifteen_content", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val leftPadding = (content.left - capsule.left).value
        val topPadding = (content.top - capsule.top).value
        val rightPadding = (capsule.right - content.right).value
        val bottomPadding = (capsule.bottom - content.bottom).value
        assertTrue("今日胶囊左内边距应 ≥11.5dp，实测 $leftPadding", leftPadding >= 11.5f)
        assertTrue("今日胶囊上内边距应 ≥11.5dp，实测 $topPadding", topPadding >= 11.5f)
        assertTrue("今日胶囊右内边距应 ≥11.5dp，实测 $rightPadding", rightPadding >= 11.5f)
        assertTrue("今日胶囊下内边距应 ≥11.5dp，实测 $bottomPadding", bottomPadding >= 11.5f)

        rule.onAllNodesWithTag("fifteen_day_detail").assertCountEquals(0)
        rule.onAllNodesWithText("最高温实线 / 最低温虚线").assertCountEquals(0)
        rule.onAllNodesWithTag("fifteen_day_col_2").assertCountEquals(1)
    }

    @Test
    fun swipeLeftOnManageDoesNotDeleteAndUndoRestores() {
        val bodies = listOf(
            testBody("mars_029", "火星"),
            testBody("earth_everest", "珠穆朗玛峰"),
            testBody("moon_017", "月球"),
            testBody("jupiter_044", "木星"),
        )
        val repo = FakeWeatherRepository(bodies, "mars_029", bodies.map { it.id })
        val settings = FakeSettingsRepository()
        rule.setContent {
            XinghouTheme(motionEnabled = false) {
                LocationsRoute(
                    weatherRepository = repo,
                    settingsRepository = settings,
                    onBack = {},
                    onSelected = {},
                )
            }
        }
        rule.waitForIdle()
        assertEquals(4, repo.savedIdsFlow.value.size)

        rule.onNodeWithTag("manage_card_mars_029").performTouchInput { swipeLeft() }
        rule.waitForIdle()

        assertTrue("左滑松手不应直接删除", repo.removeCalls.isEmpty())
        assertEquals(4, repo.savedIdsFlow.value.size)
        rule.onNodeWithTag("manage_delete_mars_029").assertExists()
        assertTrue(
            "删除按钮文本应可见",
            rule.onAllNodesWithText("删除").fetchSemanticsNodes().isNotEmpty(),
        )

        rule.onNodeWithTag("manage_delete_mars_029").performClick()
        rule.waitForIdle()

        assertEquals(listOf("mars_029"), repo.removeCalls)
        assertEquals(3, repo.savedIdsFlow.value.size)
        rule.onNodeWithText("已移除 火星").assertExists()

        rule.onNodeWithContentDescription("撤销移除").performClick()
        rule.waitForIdle()

        assertEquals(listOf("mars_029"), repo.addCalls)
        assertEquals(4, repo.savedIdsFlow.value.size)
        assertTrue(repo.savedIdsFlow.value.contains("mars_029"))
        rule.onAllNodesWithText("已移除 火星").assertCountEquals(0)
    }

    @Test
    fun multiAlertCarouselOpensCorrectDetailAndEnvironmentGroup() {
        val active = listOf(
            activeAlert("a1", "强风预警"),
            activeAlert("a2", "降温预警"),
            activeAlert("a3", "降水预警"),
        )
        val persistent = listOf(
            persistentAlert("p1", "真空环境"),
            persistentAlert("p2", "辐射环境"),
        )
        val multi = testBody("mars_029", "火星", alerts = active + persistent)
        val onlyPersistent = testBody("moon_017", "月球", alerts = persistent)
        val repo = FakeWeatherRepository(listOf(multi, onlyPersistent), "mars_029", listOf("mars_029", "moon_017"))
        val settings = FakeSettingsRepository()
        composeHome(repo, settings)

        rule.onNodeWithTag("alert_card_a1").assert(
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "第 1 条，共 3 条"),
        )
        rule.onNodeWithTag("alert_card_a2").assert(
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "第 2 条，共 3 条"),
        )

        rule.onNodeWithTag("alert_carousel").performTouchInput { swipeLeft() }
        rule.waitForIdle()

        rule.onNodeWithTag("alert_card_a2").assertIsDisplayed()
        rule.onNodeWithTag("alert_card_a2").performClick()
        rule.waitForIdle()

        rule.onNodeWithContentDescription("关闭预警提示").assertExists()
        rule.onNodeWithText("预警与风险").assertExists()
        assertTrue(
            "详情应包含环境提示分组",
            rule.onAllNodesWithText("环境提示").fetchSemanticsNodes().isNotEmpty(),
        )
        rule.onNode(
            hasTestTag("alert_detail_highlighted") and hasAnyDescendant(hasText("降温预警")),
            useUnmergedTree = true,
        ).assertExists()

        rule.onNodeWithContentDescription("关闭预警提示").performClick()
        rule.waitForIdle()
        rule.onAllNodesWithContentDescription("关闭预警提示").assertCountEquals(0)

        // 仅常驻环境提示的目的地：首页卡片直接进入环境提示组。
        repo.selectedFlow.value = onlyPersistent
        rule.waitForIdle()
        rule.onNodeWithText("真空环境").performClick()
        rule.waitForIdle()

        rule.onNodeWithContentDescription("关闭预警提示").assertExists()
        assertTrue(
            "仅常驻时详情应包含环境提示分组",
            rule.onAllNodesWithText("环境提示").fetchSemanticsNodes().isNotEmpty(),
        )
        rule.onAllNodesWithText("预警与风险").assertCountEquals(0)
    }

    @Test
    fun firstPersonAtmosphereSnapshotsDistinguishAirlessSkyFromScintillation() {
        rule.mainClock.autoAdvance = false
        val base = testBody("earth_a", "夜空")
        val holder = WeatherSceneSessionHolder()
        val repo = FakeWeatherRepository(listOf(base), base.id, listOf(base.id))
        val settings = FakeSettingsRepository()
        WeatherSceneRuntime.applyDebugOverride("high", false)
        try {
            rule.setContent {
                XinghouTheme(motionEnabled = true) { HomeRoute(repo, settings, {}, {}, {}, sceneHolder = holder) }
            }
            rule.waitUntil(12_000) {
                rule.mainClock.advanceTimeBy(48)
                holder.status.surfaceReady
            }
            val session = checkNotNull(holder.session)
            fun pixels(kind: SceneKind, t: Float, stars: Boolean = true, height: Int = 720): IntArray {
                val body = base.copy(scene = base.scene.copy(kind = kind), solarElevationDeg = -36.0, condition = "晴")
                val spec = WeatherSceneAdapter.from(body, epochMillis = 0L)
                val plan = FramePlanner.plan(spec, QualityTier.HIGH)
                val ready = java.util.concurrent.ArrayBlockingQueue<android.graphics.Bitmap>(1)
                session.requestSnapshotFor(plan.copy(
                    starIntensity = if (stars) plan.starIntensity else 0f,
                    cloudBankLayers = emptyList(), hazeDensity = 0f,
                ), 360, height, 1f, opaque = true, timeSeconds = t) { if (it != null) ready.offer(it) }
                val bitmap = checkNotNull(ready.poll(5, java.util.concurrent.TimeUnit.SECONDS))
                val rows = minOf(height, 360)
                return IntArray(360 * rows).also {
                    bitmap.getPixels(it, 0, 360, 0, 0, 360, rows)
                    bitmap.recycle()
                }
            }
            fun changed(a: IntArray, b: IntArray) = a.indices.count {
                kotlin.math.abs((a[it] and 255) - (b[it] and 255)) > 3
            }
            val vacuum = SceneKind.MOON_NIGHT
            val air = SceneKind.EARTH_NIGHT_CLOUD
            val moon = pixels(vacuum, 0f)
            assertTrue("无大气星空必须有星", changed(moon, pixels(vacuum, 0f, false)) > 20)
            assertEquals("真空恒星不应呼吸", 0, changed(moon, pixels(vacuum, 0.43f)))
            val night = pixels(air, 0f)
            assertTrue("不能整片按秒循环", changed(night, pixels(air, 1f)) > 10)
            // 同一世界宽 0.72，同一相位；卡片中心 0.185 对应 500px 高竖幅的第 92.5 行。
            for (kind in listOf(SceneKind.SUN_PHOTOSPHERE, SceneKind.JUPITER_BANDS)) {
                val sky = pixels(kind, 873.25f, height = 500)
                val card = pixels(kind, 873.25f, height = 99)
                val mismatch = card.indices.count { i ->
                    val a = card[i]
                    val b = sky[i + 43 * 360]
                    abs(((a ushr 16) and 255) - ((b ushr 16) and 255)) > 5
                }
                assertTrue("$kind 卡片与首页相位或投影错位 $mismatch", mismatch < card.size / 100)
                assertTrue("$kind 卡片不能为空", card.toSet().size > 100)
            }
            val sun = SceneKind.SUN_PHOTOSPHERE
            assertTrue("外层等离子体应持续流动", changed(pixels(sun, 0f), pixels(sun, 0.6f)) > 1000)
        } finally {
            rule.runOnIdle { holder.release() }
            WeatherSceneRuntime.reset()
        }
    }

    @Test
    fun heldHalfSwipeKeepsWeatherMovingAndReversesWithoutSelecting() {
        val cities = listOf("earth_a", "earth_b").map { id ->
            val base = testBody(id, id)
            base.copy(
                parentBodyId = "earth",
                condition = "暴雪",
                scene = base.scene.copy(kind = SceneKind.EARTH_NIGHT_CLOUD),
            )
        }
        val repo = FakeWeatherRepository(cities, cities.first().id, cities.map { it.id })
        val settings = FakeSettingsRepository()
        val holder = WeatherSceneSessionHolder()
        rule.mainClock.autoAdvance = false
        WeatherSceneRuntime.applyDebugOverride("high", false)
        try {
            rule.setContent {
                XinghouTheme(motionEnabled = true) {
                    HomeRoute(repo, settings, {}, {}, {}, sceneHolder = holder)
                }
            }
            rule.waitUntil(10_000) {
                rule.mainClock.advanceTimeBy(48)
                holder.status.surfaceReady
            }
            rule.mainClock.advanceTimeBy(300)
            rule.onRoot().performTouchInput {
                down(Offset(width * 0.85f, height * 0.18f))
                moveTo(Offset(width * 0.72f, height * 0.18f), 100)
                moveTo(Offset(width * 0.33f, height * 0.18f), 200)
            }
            // 手指停在翻页中点；取系统合成后的帧，包含 TextureView。旧路径此处只有渐变桥。
            val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
            rule.mainClock.advanceTimeBy(400)
            val incoming = rule.onNode(hasTestTag("home_list") and hasAnyDescendant(hasText("earth_b", substring = true)))
                .getUnclippedBoundsInRoot()
            val position = incoming.left.value / (incoming.right - incoming.left).value
            assertTrue("拖动未到翻页中点：$position", position in 0.42f..0.58f)
            Thread.sleep(250)
            val first = automation.takeScreenshot()
            Thread.sleep(320)
            val next = automation.takeScreenshot()
            var changed = 0
            var samples = 0
            for (y in first.height / 10 until first.height / 4 step 3) {
                for (x in first.width / 8 until first.width * 7 / 8 step 3) {
                    val delta = (first.getPixel(x, y) and 255) - (next.getPixel(x, y) and 255)
                    if (abs(delta) > 3) changed++
                    samples++
                }
            }
            first.recycle()
            next.recycle()
            rule.onRoot().performTouchInput {
                moveTo(Offset(width * 0.85f, height * 0.18f), 300)
                up()
            }
            rule.mainClock.advanceTimeBy(1_000)
            rule.waitForIdle()
            assertTrue("半滑停留时气候被冻结：$changed/$samples", changed > samples / 500)
            assertTrue("回拖不应提交新城市", repo.selectCalls.isEmpty())
        } finally {
            rule.runOnIdle { holder.release() }
            WeatherSceneRuntime.reset()
        }
    }

    @Test
    fun pageSheetsResolveTriggerPageWhileSelectedBodyLags() {
        val mars = testBody("mars_029", "火星")
        val everestBase = testBody("earth_everest", "珠穆朗玛峰")
        val everest = everestBase.copy(
            condition = "雪",
            forecast = everestBase.forecast.mapIndexed { i, day -> day.copy(label = "雪日$i", condition = "雪") },
            forecast15 = everestBase.forecast15.mapIndexed { i, day ->
                day.copy(dateText = "02/${(i + 1).toString().padStart(2, '0')}")
            },
            advice = listOf(
                LifeAdvice("专属", "dot", AdviceIcon.OBSERVE, "珠峰站点原因", "珠峰站点详情"),
            ),
        )
        val repo = FakeWeatherRepository(listOf(mars, everest), "mars_029", listOf("mars_029", "earth_everest"))
        repo.holdSelection = true
        composeHome(repo, FakeSettingsRepository())

        // 外层分页滑到第二页，但选中项回写尚未到达，selectedBody 仍是第一页。
        rule.onRoot().performTouchInput {
            swipe(
                start = Offset(width * 0.8f, height * 0.16f),
                end = Offset(width * 0.2f, height * 0.16f),
                durationMillis = 300,
            )
        }
        rule.waitForIdle()
        assertTrue("外层分页应触发第二页选中", repo.selectCalls.contains("earth_everest"))
        assertEquals("mars_029", repo.selectedFlow.value?.id)

        // 15 日 Sheet 展示触发页（珠峰）的日期，而不是滞后选中项（火星）的日期。
        // 相邻页预组合会同时保留两页的 15 日入口，取当前可见的第二页入口。
        rule.onAllNodesWithContentDescription("15 日预报")[1].performClick()
        rule.waitForIdle()
        assertTrue(
            "15 日 Sheet 应显示当前页日期",
            rule.onAllNodesWithText("02/01").fetchSemanticsNodes().isNotEmpty(),
        )
        assertTrue(
            "15 日 Sheet 不应混入选中项滞后页面的日期",
            rule.onAllNodesWithText("12/25").fetchSemanticsNodes().isEmpty(),
        )
        rule.onNodeWithContentDescription("关闭 15 日预报").performClick()
        rule.waitForIdle()

        // 生活建议 Sheet：点击建议与三日预报列来自同一目的地。
        rule.onAllNodesWithTag("home_list")[1].performScrollToNode(hasText("生活建议"))
        rule.waitForIdle()
        rule.onNodeWithTag("advice_tile_0").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("珠峰站点原因").assertExists()
        assertTrue(
            "生活建议三日列应使用当前页预报",
            rule.onAllNodesWithText("雪日0").fetchSemanticsNodes().isNotEmpty(),
        )
        rule.onNodeWithContentDescription("关闭生活建议").performClick()
        rule.waitForIdle()
    }

    @Test
    fun backKeyDismissesSheetWithAnimationWhenMotionEnabled() {
        val body = testBody("mars_029", "火星")
        val repo = FakeWeatherRepository(listOf(body), "mars_029", listOf("mars_029"))
        val settings = FakeSettingsRepository()
        val motion = mutableStateOf(false)
        rule.setContent {
            XinghouTheme(motionEnabled = motion.value) {
                HomeRoute(
                    weatherRepository = repo,
                    settingsRepository = settings,
                    onOpenManage = {},
                    onOpenAdd = {},
                    onOpenSettings = {},
                )
            }
        }
        rule.waitForIdle()

        rule.onNodeWithContentDescription("15 日预报").performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("关闭 15 日预报").assertExists()

        // 退场测试阶段暂停测试时钟，逐帧验证 Sheet 不瞬时消失。
        rule.mainClock.autoAdvance = false
        motion.value = true
        rule.mainClock.advanceTimeByFrame()
        rule.mainClock.advanceTimeBy(32)

        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            rule.activity.onBackPressedDispatcher.onBackPressed()
        }
        rule.onNodeWithContentDescription("关闭 15 日预报").assertExists()

        rule.mainClock.advanceTimeBy(16)
        rule.onNodeWithContentDescription("关闭 15 日预报").assertExists()

        rule.mainClock.advanceTimeBy(1_200)
        rule.mainClock.advanceTimeByFrame()

        motion.value = false
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        rule.onAllNodesWithContentDescription("关闭 15 日预报").assertCountEquals(0)
    }

    @Test
    fun u16NonHourlySwipesPageButHourlySwipeStaysOnBody() {
        val mars = testBody("mars_029", "火星")
        val everest = testBody("earth_everest", "珠穆朗玛峰")
        val repo = FakeWeatherRepository(listOf(mars, everest), "mars_029", listOf("mars_029", "earth_everest"))
        val settings = FakeSettingsRepository()
        composeHome(repo, settings)

        rule.onNodeWithText("火星").assertIsDisplayed()

        // 非 24 小时区域横滑：外层分页切换目的地。
        rule.onRoot().performTouchInput {
            swipe(
                start = Offset(width * 0.8f, height * 0.16f),
                end = Offset(width * 0.2f, height * 0.16f),
                durationMillis = 300,
            )
        }
        rule.waitForIdle()
        assertTrue("外层分页应写回新目的地", repo.selectCalls.contains("earth_everest"))
        rule.onNodeWithText("珠穆朗玛峰").assertIsDisplayed()

        // 回到第一页。
        rule.onRoot().performTouchInput {
            swipe(
                start = Offset(width * 0.2f, height * 0.16f),
                end = Offset(width * 0.8f, height * 0.16f),
                durationMillis = 300,
            )
        }
        rule.waitForIdle()
        rule.onNodeWithText("火星").assertIsDisplayed()
        val selectCallsBefore = repo.selectCalls.toList()

        // 滚动到逐时区，对 24 小时横滑列表左滑：只滚动内部列表，不切页。
        // 先滚到更靠后的「观测」再回滚到「现在」，使逐时行从上方进入视口，避免停在底部被 Dock 遮挡。
        val pageList = rule.onNode(hasTestTag("home_list") and hasAnyDescendant(hasText("火星")))
        pageList.performScrollToNode(hasText("观测"))
        rule.waitForIdle()
        pageList.performScrollToNode(hasText("现在"))
        rule.waitForIdle()
        val hourlyRow = rule.onNode(
            hasContentDescription("24 小时逐时天气，横向滑动查看") and
                hasAnyAncestor(hasTestTag("home_list") and hasAnyDescendant(hasText("火星"))),
        )
        hourlyRow.assertExists()
        hourlyRow.assertIsDisplayed()
        val rowBounds = hourlyRow.getUnclippedBoundsInRoot()
        assertTrue(
            "横滑前不应出现靠后的小时列",
            rule.onAllNodesWithText("18时").fetchSemanticsNodes().isEmpty(),
        )
        hourlyRow.performTouchInput {
            swipe(
                start = Offset(width * 0.8f, height * 0.5f),
                end = Offset(width * 0.2f, height * 0.5f),
                durationMillis = 400,
            )
        }
        rule.waitForIdle()
        val visibleTimes = rule.onAllNodesWithText("时", substring = true).fetchSemanticsNodes().mapNotNull { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
        }
        assertTrue(
            "24 小时横滑应产生内部滚动；rowBounds=$rowBounds selectCalls=${repo.selectCalls} times=$visibleTimes",
            rule.onAllNodesWithText("18时").fetchSemanticsNodes().isNotEmpty(),
        )
        hourlyRow.performScrollToIndex(24)
        rule.waitForIdle()
        hourlyRow.performTouchInput {
            swipe(Offset(width * 0.9f, height * 0.5f), Offset(width * 0.1f, height * 0.5f), 170)
        }
        rule.waitForIdle()
        assertEquals("24 小时横滑不应切页", selectCallsBefore, repo.selectCalls)
        rule.onNodeWithContentDescription("第 1 个目的地，共 2 个，点击切换到下一个").assertExists()
    }

    @Test
    fun touchTargetsAreAtLeast48Dp() {
        val mars = testBody("mars_029", "火星")
        val everest = testBody("earth_everest", "珠穆朗玛峰")
        val repo = FakeWeatherRepository(listOf(mars, everest), "mars_029", listOf("mars_029", "earth_everest"))
        val settings = FakeSettingsRepository()
        val route = mutableStateOf("home")
        rule.setContent {
            XinghouTheme(motionEnabled = false) {
                when (route.value) {
                    "home" -> HomeRoute(
                        weatherRepository = repo,
                        settingsRepository = settings,
                        onOpenManage = {},
                        onOpenAdd = {},
                        onOpenSettings = { route.value = "settings" },
                    )
                    else -> SettingsRoute(
                        onBack = { route.value = "home" },
                        settingsRepository = settings,
                    )
                }
            }
        }
        rule.waitForIdle()

        rule.onNodeWithTag("dock_manage").assertMinTouchTarget("Dock 管理")
        rule.onNodeWithTag("dock_add").assertMinTouchTarget("Dock 添加")
        rule.onNodeWithTag("dock_indicator").assertMinTouchTarget("Dock 分页指示")

        val homeList = rule.onAllNodesWithTag("home_list")[0]
        homeList.performScrollToNode(hasText("生活建议"))
        rule.waitForIdle()
        rule.onAllNodesWithTag("advice_tile_0")[0].assertMinTouchTarget("生活建议 tile")

        homeList.performScrollToNode(hasText("预报"))
        rule.waitForIdle()
        rule.onAllNodesWithContentDescription("15 日预报")[0].performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("关闭 15 日预报").assertMinTouchTarget("15 日 Sheet 关闭")
        rule.onNodeWithTag("fifteen_day_col_2").assertMinTouchTarget("15 日列")
        rule.onNodeWithContentDescription("关闭 15 日预报").performClick()
        rule.waitForIdle()

        homeList.performScrollToNode(hasTestTag("footer_data_note"))
        rule.waitForIdle()
        val footer = rule.onAllNodesWithTag("footer_data_note")[0]
        footer.assertMinTouchTarget("数据说明入口")
        footer.performClick()
        rule.waitForIdle()

        rule.onNodeWithContentDescription("温度单位，当前 °C，点击切换").assertMinTouchTarget("设置温度单位行")
        rule.onNodeWithContentDescription("查看素材与许可").assertMinTouchTarget("设置素材与许可行")
        rule.onNodeWithContentDescription("查看素材与许可").performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("关闭素材与许可").assertMinTouchTarget("许可 Sheet 关闭")
    }
}
