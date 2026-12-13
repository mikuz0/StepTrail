package com.pandakind.steptrail.ui.main

import com.pandakind.steptrail.domain.model.TrackPoint
import com.pandakind.steptrail.domain.repository.WalkRepository
import com.pandakind.steptrail.domain.usecase.StartWalkUseCase
import com.pandakind.steptrail.util.haversineDistance
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Date

/**
 * Контроллер логики трекинга.
 * Вынесен из ViewModel для тестируемости.
 * Не зависит от Android Framework.
 */
class TrackingController(
    private val startWalkUseCase: StartWalkUseCase,
    private val repository: WalkRepository
) {
    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private var currentWalkId: Long = 0L
    private var lastLocationPoint: TrackPoint? = null
    private var totalDistanceMeters: Double = 0.0
    internal var startTimeMillis: Long = 0L

    /**
     * Запускает или останавливает прогулку.
     */
    suspend fun toggleTracking() {
        if (_uiState.value.isTracking) {
            stopTracking()
        } else {
            startTracking()
        }
    }

    /**
     * Запускает новую прогулку.
     */
    private suspend fun startTracking() {
        currentWalkId = startWalkUseCase.execute()
        startTimeMillis = System.currentTimeMillis()
        totalDistanceMeters = 0.0
        lastLocationPoint = null

        _uiState.update { state ->
            state.copy(
                isTracking = true,
                walkId = currentWalkId,
                currentSpeedKmh = 0.0,
                avgSpeedKmh = 0.0,
                distanceKm = 0.0,
                durationSeconds = 0,
                gpsStatus = GpsStatus.SEARCHING
            )
        }
    }

    /**
     * Останавливает прогулку.
     */
    private suspend fun stopTracking() {
        val durationSeconds = (System.currentTimeMillis() - startTimeMillis) / 1000
        val avgSpeedMps = if (durationSeconds > 0) totalDistanceMeters / durationSeconds else 0.0

        repository.finishWalk(
            walkId = currentWalkId,
            durationSeconds = durationSeconds,
            distanceMeters = totalDistanceMeters,
            avgSpeedMps = avgSpeedMps
        )

        _uiState.update { state ->
            state.copy(
                isTracking = false,
                currentSpeedKmh = 0.0,
                avgSpeedKmh = 0.0,
                distanceKm = totalDistanceMeters / 1000.0,
                durationSeconds = durationSeconds
            )
        }
    }

    /**
     * Обрабатывает обновление геолокации.
     * @return true если точка была сохранена, false если пропущена
     */
    suspend fun processLocationUpdate(location: LocationData): Boolean {
        // Обновляем статус GPS
        _uiState.update { it.copy(gpsStatus = GpsStatus.ACTIVE) }

        // Обновляем текущую скорость
        val currentSpeedKmh = location.speed * 3.6
        _uiState.update { it.copy(currentSpeedKmh = currentSpeedKmh) }

        // Создаём точку
        val currentPoint = TrackPoint(
            walkId = currentWalkId,
            latitude = location.latitude,
            longitude = location.longitude,
            accuracy = location.accuracy,
            timestamp = Date(),
            speed = location.speed
        )

        // Считаем расстояние от предыдущей точки
        val distance = lastLocationPoint?.let { last ->
            haversineDistance(
                last.latitude, last.longitude,
                location.latitude, location.longitude
            )
        } ?: 0.0

        // ВСЕГДА обновляем lastLocationPoint
        lastLocationPoint = currentPoint

        // Накапливаем дистанцию только если прошли >= 0.3 м
        if (distance >= 0.3) {
            totalDistanceMeters += distance

            // Сохраняем точку в БД
            repository.saveTrackPoint(currentPoint)

            // Обновляем UI
            val elapsed = (System.currentTimeMillis() - startTimeMillis) / 1000
            val avgSpeed = if (elapsed > 0) totalDistanceMeters / elapsed else 0.0

            _uiState.update { state ->
                state.copy(
                    distanceKm = totalDistanceMeters / 1000.0,
                    avgSpeedKmh = avgSpeed * 3.6,
                    durationSeconds = elapsed
                )
            }
            return true
        }
        return false
    }

    /**
     * Обновляет длительность из таймера.
     */
    internal fun updateDuration(durationSeconds: Long) {
        _uiState.update { it.copy(durationSeconds = durationSeconds) }
    }

    /**
     * Данные геолокации для обработки.
     */
    data class LocationData(
        val latitude: Double,
        val longitude: Double,
        val accuracy: Float,
        val speed: Float
    )
}
