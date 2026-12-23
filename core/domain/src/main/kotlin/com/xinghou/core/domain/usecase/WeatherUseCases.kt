package com.xinghou.core.domain.usecase

import com.xinghou.core.domain.repository.WeatherRepository
import com.xinghou.core.model.CelestialBody
import kotlinx.coroutines.flow.Flow

class ObserveSelectedBodyUseCase(
    private val repository: WeatherRepository,
) {
    operator fun invoke(): Flow<CelestialBody?> = repository.observeSelectedBody()
}

class ObserveBodiesUseCase(
    private val repository: WeatherRepository,
) {
    operator fun invoke(): Flow<List<CelestialBody>> = repository.observeBodies()
}

class ObserveSavedBodyIdsUseCase(
    private val repository: WeatherRepository,
) {
    operator fun invoke(): Flow<List<String>> = repository.observeSavedBodyIds()
}

class SelectBodyUseCase(
    private val repository: WeatherRepository,
) {
    suspend operator fun invoke(bodyId: String) = repository.selectBody(bodyId)
}

class AddSavedBodyUseCase(
    private val repository: WeatherRepository,
) {
    suspend operator fun invoke(bodyId: String) = repository.addSavedBody(bodyId)
}

class RemoveSavedBodyUseCase(
    private val repository: WeatherRepository,
) {
    suspend operator fun invoke(bodyId: String) = repository.removeSavedBody(bodyId)
}

class ResetSavedBodiesUseCase(
    private val repository: WeatherRepository,
) {
    suspend operator fun invoke() = repository.resetSavedBodies()
}

class RefreshEarthUseCase(
    private val repository: WeatherRepository,
) {
    suspend operator fun invoke(): Result<Unit> = repository.refreshEarth()
}
