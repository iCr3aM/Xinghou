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

class SelectBodyUseCase(
    private val repository: WeatherRepository,
) {
    suspend operator fun invoke(bodyId: String) = repository.selectBody(bodyId)
}

class RefreshEarthUseCase(
    private val repository: WeatherRepository,
) {
    suspend operator fun invoke(): Result<Unit> = repository.refreshEarth()
}