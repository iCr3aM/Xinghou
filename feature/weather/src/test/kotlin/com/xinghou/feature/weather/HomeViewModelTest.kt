package com.xinghou.feature.weather

import com.xinghou.core.domain.destinations.SavedDestinations
import com.xinghou.feature.weather.home.cloudCrossing
import com.xinghou.core.domain.repository.SettingsRepository
import com.xinghou.core.domain.repository.WeatherRepository
import com.xinghou.core.model.AlertSeverity
import com.xinghou.core.model.BodyType
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.EnvironmentPill
import com.xinghou.core.model.PillKind
import com.xinghou.core.model.SceneKind
import com.xinghou.core.model.SceneSpec
import com.xinghou.core.model.TemperatureKind
import com.xinghou.core.model.TemperatureUnit
import com.xinghou.core.model.WeatherAlert
import androidx.compose.ui.graphics.Color
import com.xinghou.core.scene.HeroPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
    @Test fun closeCloudCrossesBothDirectionsBeforeMidpoint() {
        assertEquals(0f, cloudCrossing(0f))
        assertEquals(0f, cloudCrossing(1f))
        assertEquals(1f, cloudCrossing(0.30f))
        assertEquals(cloudCrossing(0.42f), cloudCrossing(-0.42f))
        assertTrue(cloudCrossing(0.5f) > 0f)
    }

    @Test fun swipeReadingsFadeBeforeTitleAndNeverOverlap() {
        assertEquals(1f, heroInk(0f, temperature = true))
        assertTrue(heroInk(0.26f, true) < heroInk(0.26f, false))
        for (i in 0..100) {
            val t = i / 100f
            for (temp in listOf(false, true)) {
                assertEquals(heroInk(t, temp), heroInk(-t, temp))
                assertEquals(0f, heroInk(t, temp) * heroInk(t - 1f, temp))
            }
        }
    }

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun body(id: String, alerts: List<WeatherAlert> = emptyList()): CelestialBody = CelestialBody(
        id = id,
        parentBodyId = id,
        parentNameZh = "测试",
        nameZh = "测试$id",
        nameEn = "Test",
        bodyType = BodyType.PLANET,
        landable = true,
        primaryMetricLabel = "地表温度",
        temperatureKind = TemperatureKind.SURFACE,
        locationName = "测试",
        condition = "晴",
        temperatureC = 10,
        highC = 15,
        lowC = 5,
        environmentPill = EnvironmentPill("空气优", PillKind.AIR_QUALITY),
        scene = SceneSpec(SceneKind.EARTH_NIGHT_CLOUD, 0, 0, 0, 0, 0, 0, 0, 0),
        forecast = emptyList(),
        hourly = emptyList(),
        details = emptyList(),
        advice = emptyList(),
        alerts = alerts,
    )

    private fun alert(id: String) = WeatherAlert(
        id = id,
        dedupeKey = id,
        title = "标题$id",
        severity = AlertSeverity.NOTICE,
        updatedAtMillis = 0L,
        body = "正文$id",
    )

    /** 内存实现，删除与回退复用真实的 SavedDestinations 规则，不 mock 仓库行为。 */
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

        override fun observeBodies(): Flow<List<CelestialBody>> = bodiesFlow
        override fun observeSelectedBody(): Flow<CelestialBody?> = selectedFlow
        override fun observeSavedBodyIds(): Flow<List<String>> = savedIdsFlow

        override suspend fun selectBody(bodyId: String) {
            selectCalls += bodyId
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

    private fun TestScope.collectState(viewModel: HomeViewModel) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
    }

    @Test
    fun initialStateReflectsRepositoryAndSettings() = runTest(dispatcher) {
        val bodies = listOf(body("mars"), body("everest"), body("moon"))
        val repo = FakeWeatherRepository(bodies, "everest", listOf("mars", "everest", "moon"))
        val settings = FakeSettingsRepository(TemperatureUnit.FAHRENHEIT)
        val viewModel = HomeViewModel(repo, settings)

        // 未订阅时使用初始占位状态。
        assertEquals(HomeUiState(), viewModel.uiState.value)
        assertTrue(viewModel.uiState.value.isLoading)
        assertNull(viewModel.uiState.value.selectedBody)

        collectState(viewModel)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("everest", state.selectedBody?.id)
        assertEquals(listOf("mars", "everest", "moon"), state.bodies.map { it.id })
        assertEquals(listOf("mars", "everest", "moon"), state.savedBodyIds)
        assertEquals(listOf("mars", "everest", "moon"), state.savedBodies.map { it.id })
        assertEquals(1, state.selectedIndex)
        assertEquals(TemperatureUnit.FAHRENHEIT, state.temperatureUnit)
        assertFalse(state.isLoading)
        assertNull(state.error)
        assertTrue(state.alerts.isEmpty())
    }

    @Test
    fun toggleTemperatureUnitCyclesAndPersistsEachChange() = runTest(dispatcher) {
        val bodies = listOf(body("mars"), body("everest"))
        val repo = FakeWeatherRepository(bodies, "mars", listOf("mars", "everest"))
        val settings = FakeSettingsRepository(TemperatureUnit.CELSIUS)
        val viewModel = HomeViewModel(repo, settings)
        collectState(viewModel)
        advanceUntilIdle()
        assertEquals(TemperatureUnit.CELSIUS, viewModel.uiState.value.temperatureUnit)

        viewModel.toggleTemperatureUnit()
        advanceUntilIdle()
        assertEquals(TemperatureUnit.FAHRENHEIT, viewModel.uiState.value.temperatureUnit)

        viewModel.toggleTemperatureUnit()
        advanceUntilIdle()
        assertEquals(TemperatureUnit.KELVIN, viewModel.uiState.value.temperatureUnit)

        viewModel.toggleTemperatureUnit()
        advanceUntilIdle()
        assertEquals(TemperatureUnit.CELSIUS, viewModel.uiState.value.temperatureUnit)

        assertEquals(
            listOf(TemperatureUnit.FAHRENHEIT, TemperatureUnit.KELVIN, TemperatureUnit.CELSIUS),
            settings.persisted,
        )
        assertEquals(TemperatureUnit.CELSIUS, settings.unitFlow.value)
    }

    @Test
    fun selectPageWritesThroughRepositoryOnlyForSavedPages() = runTest(dispatcher) {
        val bodies = listOf(body("mars"), body("everest"), body("moon"))
        val repo = FakeWeatherRepository(bodies, "mars", listOf("mars", "everest"))
        val settings = FakeSettingsRepository()
        val viewModel = HomeViewModel(repo, settings)
        collectState(viewModel)
        advanceUntilIdle()

        viewModel.selectPage("everest")
        advanceUntilIdle()
        assertEquals(listOf("everest"), repo.selectCalls)
        assertEquals("everest", viewModel.uiState.value.selectedBody?.id)
        assertEquals(1, viewModel.uiState.value.selectedIndex)

        // 当前页、未添加目的地都不触发仓库写入。
        viewModel.selectPage("everest")
        viewModel.selectPage("moon")
        advanceUntilIdle()
        assertEquals(listOf("everest"), repo.selectCalls)
        assertEquals("everest", viewModel.uiState.value.selectedBody?.id)
    }

    @Test
    fun selectNextAndPreviousWrapAroundSavedBodies() = runTest(dispatcher) {
        val bodies = listOf(body("mars"), body("everest"), body("moon"))
        val repo = FakeWeatherRepository(bodies, "mars", listOf("mars", "everest", "moon"))
        val settings = FakeSettingsRepository()
        val viewModel = HomeViewModel(repo, settings)
        collectState(viewModel)
        advanceUntilIdle()

        viewModel.selectNext()
        advanceUntilIdle()
        assertEquals("everest", viewModel.uiState.value.selectedBody?.id)

        viewModel.selectNext()
        advanceUntilIdle()
        assertEquals("moon", viewModel.uiState.value.selectedBody?.id)

        viewModel.selectNext()
        advanceUntilIdle()
        assertEquals("mars", viewModel.uiState.value.selectedBody?.id)

        viewModel.selectPrevious()
        advanceUntilIdle()
        assertEquals("moon", viewModel.uiState.value.selectedBody?.id)
        assertEquals(listOf("everest", "moon", "mars", "moon"), repo.selectCalls)
    }

    @Test
    fun removingSelectedPageFallsBackToNeighborThroughRepository() = runTest(dispatcher) {
        val bodies = listOf(body("mars"), body("everest"), body("moon"))
        val repo = FakeWeatherRepository(bodies, "everest", listOf("mars", "everest", "moon"))
        val settings = FakeSettingsRepository()
        val viewModel = HomeViewModel(repo, settings)
        collectState(viewModel)
        advanceUntilIdle()

        repo.removeSavedBody("everest")
        advanceUntilIdle()
        assertEquals(listOf("mars", "moon"), viewModel.uiState.value.savedBodyIds)
        assertEquals("moon", viewModel.uiState.value.selectedBody?.id)
        assertEquals(1, viewModel.uiState.value.selectedIndex)
        assertEquals(listOf("everest"), repo.removeCalls)

        // 删除后旧页不再可写回。
        viewModel.selectPage("everest")
        advanceUntilIdle()
        assertEquals(emptyList<String>(), repo.selectCalls)
        assertEquals("moon", viewModel.uiState.value.selectedBody?.id)

        // 删除当前页首个项时回退到剩余相邻项。
        repo.selectBody("mars")
        advanceUntilIdle()
        repo.removeSavedBody("mars")
        advanceUntilIdle()
        assertEquals(listOf("moon"), viewModel.uiState.value.savedBodyIds)
        assertEquals("moon", viewModel.uiState.value.selectedBody?.id)
        assertEquals(0, viewModel.uiState.value.selectedIndex)

        // 仅剩 1 项时仓库拒绝删除，选中保持不变。
        repo.removeSavedBody("moon")
        advanceUntilIdle()
        assertEquals(listOf("moon"), viewModel.uiState.value.savedBodyIds)
        assertEquals("moon", viewModel.uiState.value.selectedBody?.id)
    }

    @Test
    fun alertsAndLoadingFollowSelectedBodyChanges() = runTest(dispatcher) {
        val mars = body("mars", alerts = listOf(alert("a1"), alert("a2")))
        val everest = body("everest")
        val repo = FakeWeatherRepository(listOf(mars, everest), "mars", listOf("mars", "everest"))
        val settings = FakeSettingsRepository()
        val viewModel = HomeViewModel(repo, settings)
        collectState(viewModel)
        advanceUntilIdle()

        assertEquals(listOf("a1", "a2"), viewModel.uiState.value.alerts.map { it.id })

        repo.selectBody("everest")
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.alerts.isEmpty())
        assertFalse(viewModel.uiState.value.isLoading)

        // 选中数据源为空时回到加载态，不保留旧选中。
        repo.selectedFlow.value = null
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isLoading)
        assertNull(viewModel.uiState.value.selectedBody)
        assertEquals(0, viewModel.uiState.value.selectedIndex)
    }

    private fun palette(top: Long, mid: Long, bottom: Long) = HeroPalette(
        top = Color(top),
        mid = Color(mid),
        bottom = Color(bottom),
        accentStart = Color(0xFF888888),
        accentMid = Color(0xFF888888),
        accentEnd = Color(0xFF888888),
        dustLevel = 0f,
        contentTop = Color(top),
        contentMid = Color(mid),
        contentBottom = Color(bottom),
        cardTint = Color.Transparent,
        cardStroke = Color.Transparent,
        divider = Color.Transparent,
        textSecondary = Color.White,
    )

    @Test
    fun homeBackdropInterpolatesBetweenPagesAndClampsEdges() {
        val a = palette(0xFF000000, 0xFF000000, 0xFF000000)
        val b = palette(0xFF646464, 0xFFC8C8C8, 0xFF646464)
        val palettes = listOf(a, b)
        val start = homeBackdropAt(palettes, 0, 0f)!!
        assertEquals(Color(0xFF000000), start.top)
        val half = homeBackdropAt(palettes, 0, 0.5f)!!
        assertTrue(half.top != start.top && half.top != Color(0xFF646464))
        assertTrue(half.mid != Color(0xFF000000) && half.mid != Color(0xFFC8C8C8))
        val second = homeBackdropAt(palettes, 0, 1f)!!
        assertEquals(Color(0xFFC8C8C8), second.mid)
        // 越界偏移收敛到首尾页，不产生越界或跳色
        assertEquals(start.bottom, homeBackdropAt(palettes, 0, -0.5f)!!.bottom)
        assertEquals(second.bottom, homeBackdropAt(palettes, 1, 0.5f)!!.bottom)
        assertNull(homeBackdropAt(emptyList(), 0, 0f))
    }
}
