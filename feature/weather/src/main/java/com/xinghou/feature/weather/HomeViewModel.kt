package com.xinghou.feature.weather

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.xinghou.core.domain.repository.SettingsRepository
import com.xinghou.core.domain.repository.WeatherRepository
import com.xinghou.core.domain.usecase.ObserveBodiesUseCase
import com.xinghou.core.domain.usecase.ObserveSelectedBodyUseCase
import com.xinghou.core.domain.usecase.RefreshEarthUseCase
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
    val temperatureUnit: TemperatureUnit = TemperatureUnit.CELSIUS,
    val isLoading: Boolean = true,
)

class HomeViewModel(
    observeSelectedBody: ObserveSelectedBodyUseCase,
    observeBodies: ObserveBodiesUseCase,
    private val refreshEarth: RefreshEarthUseCase,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {
    val uiState: StateFlow<HomeUiState> = combine(
        observeSelectedBody(),
        observeBodies(),
        settingsRepository.observeTemperatureUnit(),
    ) { selected, bodies, unit ->
        HomeUiState(
            selectedBody = selected,
            bodies = bodies,
            temperatureUnit = unit,
            isLoading = selected == null,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState(),
    )

    fun refresh() {
        viewModelScope.launch { refreshEarth() }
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
                        observeSelectedBody = ObserveSelectedBodyUseCase(repository),
                        observeBodies = ObserveBodiesUseCase(repository),
                        refreshEarth = RefreshEarthUseCase(repository),
                        settingsRepository = settingsRepository,
                    ) as T
                }
            }
    }
}