package com.pandakind.steptrail.ui.main

/**
 * Состояние UI главного экрана.
 */
data class MainUiState(
    val isTracking: Boolean = false,
    val currentSpeedKmh: Double = 0.0,
    val avgSpeedKmh: Double = 0.0,
    val distanceKm: Double = 0.0,
    val durationSeconds: Long = 0,
    val gpsStatus: GpsStatus = GpsStatus.NO_PERMISSION,
    val walkId: Long = 0L,
    // Новая информация о GPS:
    val accuracyMeters: Float? = null,
    val lastFixAgeSeconds: Long = 0,
    val provider: String? = null,
    val isMockLocation: Boolean = false,
    val totalPoints: Int = 0,
    val usedPoints: Int = 0,
    val filteredPoints: Int = 0,
    val filteredByReason: Map<String, Int> = emptyMap()
)

/**
 * Статус GPS-сигнала.
 *
 * NO_PERMISSION — разрешение не дано
 * GPS_OFF — геолокация выключена в системе
 * SEARCHING — разрешение есть, но фиксов ещё не было
 * WEAK_SIGNAL — фиксы есть, но accuracy > 100 м
 * ACTIVE — свежие фиксы с accuracy <= 100 м
 * STALE — последний фикс старше STALE_THRESHOLD_SECONDS (30 с)
 */
enum class GpsStatus {
    NO_PERMISSION,
    GPS_OFF,
    SEARCHING,
    WEAK_SIGNAL,
    ACTIVE,
    STALE
}
