package com.pandakind.steptrail.data.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.pandakind.steptrail.domain.model.TrackPoint
import com.pandakind.steptrail.util.haversineDistance
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.util.Date

/**
 * Обёртка над FusedLocationProviderClient для получения GPS-координат.
 * 
 * КЛЮЧЕВОЕ ИЗМЕНЕНИЕ:
 * - ВСЕ локации эмитируются в _locationFlow для UI (даже с accuracy > 100m)
 * - Это позволяет UI показывать статус GPS независимо от фильтрации
 * - Фильтр accuracy применяется ТОЛЬКО для сохранения в БД (_trackPointFlow)
 */
class LocationTracker(
    private val context: Context
) {

    private val fusedClient = LocationServices.getFusedLocationProviderClient(context)

    private val _locationFlow = MutableSharedFlow<Location>(
        replay = 1,
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val locationFlow: Flow<Location> = _locationFlow.asSharedFlow()

    private val _trackPointFlow = MutableSharedFlow<TrackPoint>(
        replay = 1,
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val trackPointFlow: Flow<TrackPoint> = _trackPointFlow.asSharedFlow()

    private var lastLocation: Location? = null
    private var lastTrackPoint: TrackPoint? = null

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            // Логируем КАЖДЫЙ вызов, даже если точек нет
            Log.d(TAG, "onLocationResult: ${result.locations.size} locations")
            for (location in result.locations.reversed()) {
                processLocation(location)
            }
        }
    }

    private companion object {
        const val TAG = "StepTrailGPS"
        // Порог фильтрации accuracy для сохранения в БД (в метрах)
        const val ACCURACY_THRESHOLD_M = 100f
        // Минимальное расстояние для эмита точки (в метрах)
        const val MIN_DISTANCE_M = 0.3
    }

    /**
     * Запрашивает обновления геолокации.
     */
    fun requestLocationUpdates() {
        val hasPerm = hasLocationPermission()
        Log.d(TAG, "requestLocationUpdates called, hasPermission=$hasPerm")
        if (!hasPerm) {
            Log.w(TAG, "Location permission not granted, aborting")
            return
        }

        // Ослаблены фильтры: интервал 5 сек, без фильтра по расстоянию,
        // без ожидания идеальной точности. Это убирает "blocked - too close"
        // и "blocked - too fast" в FusedLocation, из-за которых callback
        // не срабатывал, когда пользователь стоял на месте.
        val request = LocationRequest.Builder(
            Priority.PRIORITY_HIGH_ACCURACY,
            5000L // интервал 5 секунд
        ).apply {
            setMinUpdateIntervalMillis(3000L)  // минимум 3 секунды
            setMinUpdateDistanceMeters(0f)     // не фильтровать по расстоянию
            setWaitForAccurateLocation(false)  // не ждать идеальной точности
        }.build()

        try {
            fusedClient.requestLocationUpdates(
                request,
                locationCallback,
                Looper.getMainLooper()
            )
            Log.d(TAG, "FusedLocation updates requested successfully")
        } catch (e: SecurityException) {
            Log.e(TAG, "SecurityException in requestLocationUpdates", e)
        }
    }

    /**
     * Останавливает получение геолокации.
     */
    fun removeLocationUpdates() {
        Log.d(TAG, "removeLocationUpdates called")
        fusedClient.removeLocationUpdates(locationCallback)
        lastLocation = null
        lastTrackPoint = null
    }

    /**
     * Возвращает последнюю известную геопозицию (если есть).
     */
    fun getLastLocation(): Location? {
        return lastLocation
    }

    /**
     * Проверяет наличие разрешения на геолокацию.
     */
    private fun hasLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Обрабатывает полученную точку геолокации.
     * 
     * КЛЮЧЕВОЕ ИЗМЕНЕНИЕ:
     * - ВСЕ локации эмитируются в _locationFlow для UI, независимо от accuracy
     * - Фильтр accuracy применяется ТОЛЬКО для сохранения в БД (_trackPointFlow)
     */
    private fun processLocation(location: Location) {
        Log.d(
            TAG,
            "onLocation: lat=${location.latitude}, lon=${location.longitude}, " +
                    "speed=${location.speed}, acc=${location.accuracy}"
        )

        // ⚠️ ВСЕГДА эмитируем Location в UI, независимо от accuracy
        // Это позволяет UI показывать статус GPS даже при плохой точности
        _locationFlow.tryEmit(location)

        lastLocation = location

        // Фильтр по точности: для сохранения в БД используем accuracy <= 100m
        if (location.accuracy > ACCURACY_THRESHOLD_M) {
            Log.d(TAG, "Skipping trackPoint save: accuracy=${location.accuracy} > $ACCURACY_THRESHOLD_M")
            return
        }

        // Вычисляем расстояние от последней точки
        val distanceMeters = lastTrackPoint?.let { tp ->
            haversineDistance(
                tp.latitude, tp.longitude,
                location.latitude, location.longitude
            )
        } ?: 0.0

        // ⚠️ Рассчитываем скорость из расстояния, если location.speed == 0
        // (Location.getSpeed() часто возвращает 0 для NETWORK_PROVIDER)
        val calculatedSpeed = calculateSpeedFromLastPoint(location)

        // Создаём точку трека с корректной скоростью
        val trackPoint = TrackPoint(
            walkId = 0L, // будет установлено сервисом
            latitude = location.latitude,
            longitude = location.longitude,
            accuracy = location.accuracy,
            timestamp = Date(),
            speed = calculatedSpeed // используем рассчитанную скорость
        )

        // lastTrackPoint обновляем ТОЛЬКО для точек с accuracy <= 100m
        lastTrackPoint = trackPoint

        // Эмитим точку если distanceMeters >= 0.3 м
        if (distanceMeters >= MIN_DISTANCE_M) {
            Log.d(TAG, "Emitting trackPoint: distance=$distanceMeters, speed=$calculatedSpeed")
            _trackPointFlow.tryEmit(trackPoint)
        } else {
            Log.d(TAG, "Skipping: distance=$distanceMeters < $MIN_DISTANCE_M")
        }
    }

    /**
     * Рассчитывает скорость из расстояния и времени между точками.
     * Используется, когда Location.getSpeed() возвращает 0.
     */
    private fun calculateSpeedFromLastPoint(location: Location): Float {
        val lastTp = lastTrackPoint ?: return location.speed
        
        // Если location.speed > 0, используем его
        if (location.speed > 0f) {
            return location.speed
        }
        
        // Иначе вычисляем скорость из расстояния и времени
        val timeDeltaSeconds = (location.time - lastTp.timestamp.time) / 1000.0
        if (timeDeltaSeconds <= 0) {
            return 0f
        }
        
        val distance = haversineDistance(
            lastTp.latitude, lastTp.longitude,
            location.latitude, location.longitude
        )
        
        // distance (meters) / time (seconds) = speed (m/s)
        return (distance / timeDeltaSeconds).toFloat()
    }
}
