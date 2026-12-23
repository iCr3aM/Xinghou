package com.xinghou.feature.weather

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.xinghou.core.domain.repository.WeatherRepository
import com.xinghou.core.domain.usecase.ObserveBodiesUseCase
import com.xinghou.core.domain.usecase.ObserveSelectedBodyUseCase
import com.xinghou.core.domain.usecase.RefreshEarthUseCase
import com.xinghou.core.model.CelestialBody
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val selectedBody: CelestialBody? = null,
    val bodies: List<CelestialBody> = emptyList(),
    val isLoading: Boolean = true,
)

class HomeViewModel(
    observeSelectedBody: ObserveSelectedBodyUseCase,
    observeBodies: ObserveBodiesUseCase,
    private val refreshEarth: RefreshEarthUseCase,
) : ViewModel() {
    val uiState: StateFlow<HomeUiState> = combine(
        observeSelectedBody(),
        observeBodies(),
    ) { selected, bodies ->
        HomeUiState(
            selectedBody = selected,
            bodies = bodies,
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

    companion object {
        fun factory(repository: WeatherRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return HomeViewModel(
                        observeSelectedBody = ObserveSelectedBodyUseCase(repository),
                        observeBodies = ObserveBodiesUseCase(repository),
                        refreshEarth = RefreshEarthUseCase(repository),
                    ) as T
                }
            }
    }
}