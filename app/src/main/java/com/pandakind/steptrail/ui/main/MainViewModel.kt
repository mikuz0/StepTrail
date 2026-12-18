package com.pandakind.steptrail.ui.main

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pandakind.steptrail.data.location.LocationTracker
import com.pandakind.steptrail.domain.model.TrackPoint
import com.pandakind.steptrail.domain.repository.WalkRepository
import com.pandakind.steptrail.domain.usecase.StartWalkUseCase
import com.pandakind.steptrail.service.WalkTrackingService
import com.pandakind.steptrail.util.haversineDistance
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Date
import javax.inject.Inject
import kotlinx.coroutines.flow.update

/**
 * ViewModel главного экрана.
 * Управляет состоянием трекинга, работает с сервисом и repository.
 */
@HiltViewModel
class MainViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val startWalkUseCase: StartWalkUseCase,
    private val repository: WalkRepository,
    private val locationTracker: LocationTracker
) : ViewModel() {

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private var currentWalkId: Long = 0L
    private var lastLocationPoint: TrackPoint? = null
    private var totalDistanceMeters: Double = 0.0
    private var startTimeMillis: Long = 0L

    private var locationJob: Job? = null
    private var timerJob: Job? = null

    // Порог точности GPS для обновления distance (в метрах)
    private val ACCURACY_THRESHOLD_M = 100f

    /**
     * Проверяет наличие разрешения на геолокацию.
     * Должна вызываться из MainScreen после получения результата запроса разрешений.
     * 
     * @param hasPermission результат проверки разрешений
     */
    fun onPermissionsChecked(hasPermission: Boolean) {
        if (hasPermission) {
            // Разрешение есть — показываем SEARCHING (ждем первые GPS данные)
            // НЕ NO_PERMISSION, так как разрешение действительно есть!
            _uiState.update { it.copy(gpsStatus = GpsStatus.SEARCHING) }
            Log.d(TAG, "Location permission granted")
        } else {
            // Разрешения нет — показываем NO_PERMISSION
            _uiState.update { it.copy(gpsStatus = GpsStatus.NO_PERMISSION) }
            Log.w(TAG, "Location permission NOT granted")
        }
    }

    private companion object {
        const val TAG = "StepTrailVM"
    }

    /**
     * Запускает или останавливает прогулку.
     */
    fun toggleTracking() {
        if (_uiState.value.isTracking) {
            stopTracking()
        } else {
            startTracking()
        }
    }

    /**
     * Запускает новую прогулку.
     */
    private fun startTracking() {
        viewModelScope.launch(Dispatchers.IO) {
            Log.d(TAG, "startTracking() called")
            currentWalkId = startWalkUseCase.execute()
            startTimeMillis = System.currentTimeMillis()
            totalDistanceMeters = 0.0
            lastLocationPoint = null

            startTimer()
            subscribeToLocationUpdates()
            startTrackingService()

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
            Log.d(TAG, "startTracking() finished, walkId=$currentWalkId")
        }
    }

    /**
     * Запускает таймер обновления durationSeconds.
     */
    private fun startTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                if (!_uiState.value.isTracking) break
                val elapsed = (System.currentTimeMillis() - startTimeMillis) / 1000
                _uiState.update { it.copy(durationSeconds = elapsed) }
                delay(1000)
            }
        }
    }

    /**
     * Останавливает прогулку.
     */
    private fun stopTracking() {
        viewModelScope.launch(Dispatchers.IO) {
            Log.d(TAG, "stopTracking() called, totalDistance=$totalDistanceMeters")
            timerJob?.cancel()
            timerJob = null
            locationJob?.cancel()
            locationJob = null
            stopTrackingService()
            locationTracker.removeLocationUpdates()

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
    }

    /**
     * Запускает WalkTrackingService.
     */
    private fun startTrackingService() {
        val intent = Intent(context, WalkTrackingService::class.java).apply {
            action = WalkTrackingService.ACTION_START
            putExtra(WalkTrackingService.EXTRA_WALK_ID, currentWalkId)
        }
        ContextCompat.startForegroundService(context, intent)
    }

    /**
     * Останавливает WalkTrackingService.
     */
    private fun stopTrackingService() {
        val intent = Intent(context, WalkTrackingService::class.java).apply {
            action = WalkTrackingService.ACTION_STOP
        }
        context.startService(intent)
    }

    /**
     * Подписывается на обновления геолокации и обновляет UI.
     * 
     * КЛЮЧЕВОЕ ИЗМЕНЕНИЕ:
     * - UI показывает WEAK_SIGNAL при получении локации с accuracy > 100m
     * - UI показывает ACTIVE при получении локации с accuracy <= 100m
     * - UI показывает SEARCHING только когда нет НИКАКИХ данных от GPS
     * - lastLocationPoint обновляется ТОЛЬКО для accuracy <= 100m
     */
    private fun subscribeToLocationUpdates() {
        locationJob?.cancel()
        locationJob = viewModelScope.launch {
            Log.d(TAG, "Subscribed to locationFlow")
            locationTracker.locationFlow.collect { location ->
                Log.d(
                    TAG,
                    "VM got location: lat=${location.latitude}, lon=${location.longitude}, " +
                            "speed=${location.speed}, acc=${location.accuracy}"
                )

                // ⚠️ Обновляем статус GPS на основе сырых данных, независимо от фильтрации
                if (location.accuracy <= ACCURACY_THRESHOLD_M) {
                    // Точность достаточна — показываем ACTIVE
                    _uiState.update { it.copy(gpsStatus = GpsStatus.ACTIVE) }
                } else {
                    // Сырые данные есть, но точность низкая — показываем WEAK_SIGNAL
                    // Это НЕ "Поиск сигнала GPS", а "GPS данные получены, но неточные"
                    _uiState.update { it.copy(gpsStatus = GpsStatus.WEAK_SIGNAL) }
                }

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

                // ⚠️ Обновляем lastLocationPoint ТОЛЬКО для точек с accuracy <= 100m
                // Это предотвращает неточный расчёт distance при плохом GPS
                if (location.accuracy <= ACCURACY_THRESHOLD_M) {
                    // Считаем расстояние от ПРЕДЫДУЩЕЙ точки
                    val distance = lastLocationPoint?.let { last ->
                        haversineDistance(
                            last.latitude, last.longitude,
                            location.latitude, location.longitude
                        )
                    } ?: 0.0

                    // ВСЕГДА обновляем lastLocationPoint (даже если distance < 0.3)
                    lastLocationPoint = currentPoint

                    // Накапливаем дистанцию только если прошли >= 0.3 м
                    if (distance >= 0.3) {
                        totalDistanceMeters += distance
                        Log.d(TAG, "Added distance: $distance, total=$totalDistanceMeters")

                        // ⚠️ НЕ сохраняем точку в БД здесь — это делает WalkTrackingService
                        // repository.saveTrackPoint(currentPoint) // УДАЛЕНО: дублирование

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
                    } else {
                        Log.d(TAG, "Skipping: distance=$distance < 0.3")
                    }
                } else {
                    Log.d(TAG, "Skipping: accuracy=${location.accuracy} > $ACCURACY_THRESHOLD_M")
                }
            }
        }
    }
}
