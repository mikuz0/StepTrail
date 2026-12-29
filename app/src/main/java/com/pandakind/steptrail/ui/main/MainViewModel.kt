package com.pandakind.steptrail.ui.main

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pandakind.steptrail.data.location.LocationTracker
import com.pandakind.steptrail.data.location.PointQualityClassifier
import com.pandakind.steptrail.data.location.asInput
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Date
import javax.inject.Inject

/**
 * ViewModel главного экрана.
 *
 * КЛЮЧЕВОЕ ИЗМЕНЕНИЕ (v2 fix):
 * - Восстановлен локальный расчёт дистанции (как в 59766a6).
 * - Используется PointQualityClassifier вместо жёсткого порога 0.3м.
 * - Дистанция накапливается только для точек с usedForDistance=true.
 * - Расширенная индикация GPS: GPS_OFF, STALE.
 * - Таймер устаревания фиксов (30 с).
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
    private var staleCheckJob: Job? = null

    /** Последнее время получения локация (для проверки устаревания). */
    private var lastFixTimeMillis: Long = 0L

    private companion object {
        const val TAG = "StepTrailVM"
        const val STALE_THRESHOLD_SECONDS = 30L
    }

    /**
     * Проверяет наличие разрешения на геолокацию.
     */
    fun onPermissionsChecked(hasPermission: Boolean) {
        if (hasPermission) {
            // Разрешение есть — проверяем, включена ли геолокация в системе
            if (isGpsEnabled()) {
                _uiState.update { it.copy(gpsStatus = GpsStatus.SEARCHING) }
                Log.d(TAG, "Location permission granted, GPS enabled")
            } else {
                _uiState.update { it.copy(gpsStatus = GpsStatus.GPS_OFF) }
                Log.d(TAG, "Location permission granted, GPS disabled in system")
            }
        } else {
            _uiState.update { it.copy(gpsStatus = GpsStatus.NO_PERMISSION) }
            Log.w(TAG, "Location permission NOT granted")
        }
    }

    /**
     * Проверяет, включена ли геолокация в системе.
     */
    private fun isGpsEnabled(): Boolean {
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        return locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)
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

            // Сбрасываем трекер (очищаем кэш точки прошлой прогулки)
            locationTracker.reset()

            startTimer()
            startStaleCheck()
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
                    gpsStatus = GpsStatus.SEARCHING,
                    accuracyMeters = null,
                    lastFixAgeSeconds = 0,
                    provider = null,
                    isMockLocation = false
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
     * Запускает проверку устаревания GPS-фиксов.
     */
    private fun startStaleCheck() {
        staleCheckJob?.cancel()
        staleCheckJob = viewModelScope.launch {
            while (true) {
                if (!_uiState.value.isTracking) break
                if (lastFixTimeMillis > 0L) {
                    val ageSeconds = (System.currentTimeMillis() - lastFixTimeMillis) / 1000
                    _uiState.update {
                        it.copy(lastFixAgeSeconds = ageSeconds)
                    }
                    // Если фикс старше порога — STALE
                    if (ageSeconds > STALE_THRESHOLD_SECONDS) {
                        _uiState.update {
                            it.copy(gpsStatus = GpsStatus.STALE)
                        }
                    } else if (_uiState.value.gpsStatus == GpsStatus.STALE) {
                        // Если фикс обновился — возвращаемся к SEARCHING или ACTIVE
                        _uiState.update {
                            it.copy(gpsStatus = GpsStatus.SEARCHING)
                        }
                    }
                }
                delay(1000)
            }
        }
    }

    /**
     * Останавливает прогулку.
     *
     * КЛЮЧЕВОЕ ИЗМЕНЕНИЕ:
     * - Не вызывает finishWalk — это делает сервис.
     * - Только останавливает сервис и обновляет UI.
     */
    private fun stopTracking() {
        viewModelScope.launch(Dispatchers.IO) {
            Log.d(TAG, "stopTracking() called, totalDistance=$totalDistanceMeters")
            timerJob?.cancel()
            timerJob = null
            staleCheckJob?.cancel()
            staleCheckJob = null
            locationJob?.cancel()
            locationJob = null

            stopTrackingService()
            locationTracker.removeLocationUpdates()

            val durationSeconds = (System.currentTimeMillis() - startTimeMillis) / 1000
            val avgSpeedMps = if (durationSeconds > 0) totalDistanceMeters / durationSeconds else 0.0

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
     * КЛЮЧЕВОЕ ИЗМЕНЕНИЕ (v2 fix):
     * - Восстановлен локальный расчёт дистанции (как в 59766a6).
     * - Используется PointQualityClassifier для разметки качества.
     * - Дистанция накапливается только для точек с usedForDistance=true.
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

                // Обновляем время последнего фикса
                lastFixTimeMillis = System.currentTimeMillis()

                // Обновляем статус GPS
                updateGpsStatus(location)

                // Обновляем текущую скорость
                val currentSpeedKmh = location.speed * 3.6
                _uiState.update {
                    it.copy(
                        currentSpeedKmh = currentSpeedKmh,
                        accuracyMeters = location.accuracy,
                        provider = location.provider,
                        isMockLocation = location.isFromMockProvider
                    )
                }

                // Классифицируем точку
                val classification = PointQualityClassifier.classify(location.asInput(), lastLocationPoint)

                // Создаём точку трека
                val currentPoint = TrackPoint(
                    walkId = currentWalkId,
                    latitude = location.latitude,
                    longitude = location.longitude,
                    accuracy = location.accuracy,
                    timestamp = Date(location.time),
                    speed = location.speed,
                    fixTime = location.time,
                    elapsedRealtimeNanos = location.elapsedRealtimeNanos,
                    receivedAt = System.currentTimeMillis(),
                    provider = location.provider ?: "",
                    isMock = location.isFromMockProvider,
                    rawSpeed = location.speed,
                    quality = classification.quality,
                    reasons = classification.reasons,
                    usedForDistance = classification.usedForDistance
                )

                // Считаем расстояние от ПРЕДЫДУЩЕЙ точки
                val distance = lastLocationPoint?.let { last ->
                    haversineDistance(
                        last.latitude, last.longitude,
                        location.latitude, location.longitude
                    )
                } ?: 0.0

                // ВСЕГДА обновляем lastLocationPoint (даже если distance < 0.3)
                lastLocationPoint = currentPoint

                // Накапливаем дистанцию только если точка используется для расчёта
                if (classification.usedForDistance) {
                    totalDistanceMeters += distance
                    Log.d(TAG, "Added distance: $distance, total=$totalDistanceMeters")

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
                    Log.d(
                        TAG,
                        "Skipping distance: quality=${classification.quality}, " +
                                "reasons=${classification.reasons}, distance=$distance"
                    )
                }
            }
        }
    }

    /**
     * Обновляет статус GPS на основе полученной локации.
     */
    private fun updateGpsStatus(location: android.location.Location) {
        val currentStatus = _uiState.value.gpsStatus

        // Если уже STALE и получили свежую точку — возвращаемся к поиску
        if (currentStatus == GpsStatus.STALE) {
            _uiState.update { it.copy(gpsStatus = GpsStatus.SEARCHING) }
        }

        when {
            location.accuracy <= PointQualityClassifier.ACCURACY_THRESHOLD_M -> {
                _uiState.update { it.copy(gpsStatus = GpsStatus.ACTIVE) }
            }
            else -> {
                _uiState.update { it.copy(gpsStatus = GpsStatus.WEAK_SIGNAL) }
            }
        }
    }
}
