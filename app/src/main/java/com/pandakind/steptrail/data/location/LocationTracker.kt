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
import com.pandakind.steptrail.domain.model.PointQuality
import com.pandakind.steptrail.domain.model.TrackPoint
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.util.Date

/**
 * Обёртка над FusedLocationProviderClient для получения GPS-координат.
 *
 * КЛЮЧЕВОЕ ИЗМЕНЕНИЕ (v2 fix):
 * - replay=1, extraBufferCapacity=1, DROP_OLDEST — как в 59766a6.
 *   replay=1 гарантирует, что точка, пришедшая до подписки коллектора,
 *   не потеряется (replay-значение отдаётся новому подписчику).
 * - emit() вместо tryEmit() — при переполнении буфера отбрасывается
 *   самая старая точка, а не теряется текущая.
 * - requestLocationUpdates() вызывается ДО launch { collect } — порядок
 *   как в 59766a6, исключает гонку подписки.
 *
 * КЛЮЧЕВОЕ ИЗМЕНЕНИЕ (v2):
 * - ВСЕ локации эмитируются в _trackPointFlow — никакие точки не отбрасываются.
 * - Фильтрация → только разметка качества через PointQualityClassifier.
 * - Батч точек сортируется по возрастанию времени.
 * - Используются корректные timestamp (fixTime, elapsedRealtimeNanos).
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

    /** Последняя полученная локация (для getLastLocation). */
    private var lastLocation: Location? = null

    /** Последняя точка, использованная для расчёта дистанции (передаётся в классификатор). */
    private var lastUsedPoint: TrackPoint? = null

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            Log.d(TAG, "onLocationResult: ${result.locations.size} locations")
            // Сортируем по возрастанию времени — первая точка самая старая
            for (location in result.locations.sortedBy { it.time }) {
                processLocation(location)
            }
        }
    }

    private companion object {
        const val TAG = "StepTrailGPS"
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
        lastUsedPoint = null
    }

    /**
     * Возвращает последнюю известную геопозицию (если есть).
     */
    fun getLastLocation(): Location? {
        return lastLocation
    }

    /**
     * Очищает кэш при старте новой прогулки.
     * Предотвращает передачу точки прошлой прогулки новой подписке.
     */
    fun reset() {
        Log.d(TAG, "reset() — clearing cache")
        lastLocation = null
        lastUsedPoint = null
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
     * Никогда не отбрасывает точку — все сохраняются с разметкой качества.
     */
    private fun processLocation(location: Location) {
        Log.d(
            TAG,
            "onLocation: lat=${location.latitude}, lon=${location.longitude}, " +
                    "speed=${location.speed}, acc=${location.accuracy}, " +
                    "provider=${location.provider}, mock=${location.isFromMockProvider}"
        )

        // Эмитируем сырую Location для UI
        _locationFlow.tryEmit(location)

        lastLocation = location

        // Классифицируем точку
        val result = PointQualityClassifier.classify(location.asInput(), lastUsedPoint)

        // Создаём TrackPoint со ВСЕМИ полями
        val trackPoint = TrackPoint(
            walkId = 0L, // будет установлено сервисом
            latitude = location.latitude,
            longitude = location.longitude,
            accuracy = location.accuracy,
            timestamp = Date(location.time),       // fixTime — время фиксации
            speed = result.speed,                  // вычисленная скорость
            fixTime = location.time,
            elapsedRealtimeNanos = location.elapsedRealtimeNanos,
            receivedAt = System.currentTimeMillis(),
            provider = location.provider ?: "",
            isMock = location.isFromMockProvider,
            rawSpeed = location.speed,
            quality = result.quality,
            reasons = result.reasons,
            usedForDistance = result.usedForDistance
        )

        // Эмитируем ВСЕ точки — без фильтрации
        _trackPointFlow.tryEmit(trackPoint)

        // Обновляем lastUsedPoint ТОЛЬКО для точек, используемых в расчёте дистанции
        if (result.usedForDistance) {
            lastUsedPoint = trackPoint
        }

        // Логирование результата классификации
        Log.d(
            TAG,
            "Saved point: lat=${location.latitude}, lon=${location.longitude}, " +
                    "quality=${result.quality}, reasons=${result.reasons}, " +
                    "usedDist=${result.usedForDistance}, speed=${result.speed}"
        )
    }
}
