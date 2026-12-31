package com.xinghou.feature.weather

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.xinghou.core.domain.destinations.SavedDestinations
import com.xinghou.core.domain.repository.SettingsRepository
import com.xinghou.core.domain.repository.WeatherRepository
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.TemperatureUnit
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val selectedBody: CelestialBody? = null,
    val bodies: List<CelestialBody> = emptyList(),
    val savedBodyIds: List<String> = emptyList(),
    val savedBodies: List<CelestialBody> = emptyList(),
    val temperatureUnit: TemperatureUnit = TemperatureUnit.CELSIUS,
    val isLoading: Boolean = true,
    val error: String? = null,
) {
    val selectedIndex: Int
        get() = savedBodyIds.indexOf(selectedBody?.id).coerceAtLeast(0)
    val alerts get() = selectedBody?.alerts.orEmpty()
}

class HomeViewModel(
    private val weatherRepository: WeatherRepository,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {
    val uiState: StateFlow<HomeUiState> = combine(
        weatherRepository.observeSelectedBody(),
        weatherRepository.observeBodies(),
        weatherRepository.observeSavedBodyIds(),
        settingsRepository.observeTemperatureUnit(),
    ) { selected, bodies, savedIds, unit ->
        val byId = bodies.associateBy { it.id }
        // 两段式首屏：选中页优先使用已就绪的 selectedBody，其余页随后台预热逐页补齐。
        val savedBodies = savedIds.mapNotNull { id ->
            if (id == selected?.id) selected else byId[id]
        }
        HomeUiState(
            selectedBody = selected,
            bodies = bodies,
            savedBodyIds = savedIds,
            savedBodies = savedBodies,
            temperatureUnit = unit,
            isLoading = selected == null,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState(),
    )

    fun selectNext() = selectAdjacent(step = 1)

    fun selectPrevious() = selectAdjacent(step = -1)

    /** 横向分页落位后写回当前目的地；仅接受已添加列表内的页面，避免越界。 */
    fun selectPage(bodyId: String) {
        val state = uiState.value
        if (state.selectedBody?.id == bodyId) return
        if (bodyId in state.savedBodyIds) {
            viewModelScope.launch { weatherRepository.selectBody(bodyId) }
        }
    }

    private fun selectAdjacent(step: Int) {
        val state = uiState.value
        val ids = state.savedBodyIds
        val current = state.selectedBody?.id ?: return
        if (ids.size <= 1) return
        val target = if (step > 0) {
            SavedDestinations.next(ids, current)
        } else {
            SavedDestinations.previous(ids, current)
        } ?: return
        if (target != current) {
            viewModelScope.launch { weatherRepository.selectBody(target) }
        }
    }

    fun toggleTemperatureUnit() {
        viewModelScope.launch {
            settingsRepository.setTemperatureUnit(uiState.value.temperatureUnit.toggled())
        }
    }

    companion object {
        fun factory(
            repository: WeatherRepository,
            settingsRepository: SettingsRepository,
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return HomeViewModel(
                        weatherRepository = repository,
                        settingsRepository = settingsRepository,
                    ) as T
                }
            }
    }
}
