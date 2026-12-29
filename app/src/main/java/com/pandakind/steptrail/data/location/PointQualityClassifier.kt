package com.pandakind.steptrail.data.location

import com.pandakind.steptrail.domain.model.PointQuality
import com.pandakind.steptrail.domain.model.PointReason
import com.pandakind.steptrail.domain.model.TrackPoint
import com.pandakind.steptrail.util.haversineDistance

/**
 * Результат классификации GPS-точки.
 */
data class ClassificationResult(
    val quality: PointQuality,
    val reasons: Int,                       // битовая маска PointReason
    val usedForDistance: Boolean,           // участвует ли в расчёте дистанции
    val speed: Float                        // вычисленная скорость (м/с)
)

/**
 * Интерфейс входных данных для классификатора.
 * Реализуется и android.location.Location, и TrackPoint.
 */
interface GpsPointInput {
    val accuracy: Float
    val speed: Float
    val time: Long
    val elapsedRealtimeNanos: Long
    val isMock: Boolean
    val provider: String?
    val latitude: Double
    val longitude: Double
}

/**
 * Единый классификатор качества GPS-точки.
 *
 * Чистая функция без побочных эффектов. Принимает сырую точку и последнюю
 * использованную точку, возвращает разметку качества и решение об участии
 * в расчёте дистанции.
 *
 * Никогда не отбрасывает точки — все сохраняются в БД с соответствующей разметкой.
 */
object PointQualityClassifier {

    /** Порог точности GPS (метры). Точки с accuracy > этого значения получают LOW_ACCURACY. */
    const val ACCURACY_THRESHOLD_M = 100f

    /** Минимальное расстояние между точками (метры). Меньше → SMALL_STEP. */
    const val MIN_DISTANCE_M = 0.3f

    /** Порог устаревания (секунды). Больше → STALE. */
    const val STALE_THRESHOLD_SECONDS = 30L

    /**
     * Классифицирует сырую GPS-точку.
     *
     * @param location сырая точка от LocationProvider или TrackPoint
     * @param lastUsedPoint последняя точка, которая была использована для расчёта дистанции
     * @result результат классификации
     */
    fun classify(
        location: GpsPointInput,
        lastUsedPoint: TrackPoint?
    ): ClassificationResult {
        var reasons = 0
        var quality = PointQuality.GOOD

        // 1. Вычисляем скорость
        val speed = computeSpeed(location, lastUsedPoint)

        // 2. Проверяем причины (битовая маска)
        if (location.accuracy > ACCURACY_THRESHOLD_M) {
            reasons = reasons or PointReason.LOW_ACCURACY
        }

        val distanceFromLastUsed = lastUsedPoint?.let {
            haversineDistance(
                it.latitude, it.longitude,
                location.latitude, location.longitude
            )
        } ?: 0.0

        if (distanceFromLastUsed < MIN_DISTANCE_M && distanceFromLastUsed > 0.0) {
            reasons = reasons or PointReason.SMALL_STEP
        }

        // Проверка на устаревание
        if (location.time > 0L) {
            val ageSeconds = (System.currentTimeMillis() - location.time) / 1000
            if (ageSeconds > STALE_THRESHOLD_SECONDS) {
                reasons = reasons or PointReason.STALE
            }
        }

        // Проверка на mock
        if (location.isMock) {
            reasons = reasons or PointReason.MOCK
        }

        // 3. Определяем основное качество (приоритет: STALE > LOW_ACCURACY > SMALL_STEP > MOCK > GOOD)
        if ((reasons and PointReason.STALE) != 0) {
            quality = PointQuality.STALE
        } else if ((reasons and PointReason.LOW_ACCURACY) != 0) {
            quality = PointQuality.LOW_ACCURACY
        } else if ((reasons and PointReason.SMALL_STEP) != 0) {
            quality = PointQuality.SMALL_STEP
        } else if ((reasons and PointReason.MOCK) != 0) {
            quality = PointQuality.GOOD // mock не меняет качество, только флагирует
        }

        // 4. Решение об участии в расчёте дистанции
        val usedForDistance = (reasons and (PointReason.LOW_ACCURACY or PointReason.SMALL_STEP or PointReason.STALE)) == 0

        return ClassificationResult(quality, reasons, usedForDistance, speed)
    }

    /**
     * Вычисляет скорость точки.
     * Если location.speed > 0 — использует системную скорость.
     * Иначе — вычисляет Haversine по fixTime/elapsedRealtimeNanos.
     */
    private fun computeSpeed(
        location: GpsPointInput,
        lastUsedPoint: TrackPoint?
    ): Float {
        // Если системная скорость > 0, используем её
        if (location.speed > 0f) {
            return location.speed
        }

        // Иначе вычисляем из расстояния и времени
        val last = lastUsedPoint ?: return 0f

        val elapsedSeconds = if (location.elapsedRealtimeNanos > 0L && last.elapsedRealtimeNanos > 0L) {
            (location.elapsedRealtimeNanos - last.elapsedRealtimeNanos) / 1_000_000_000.0
        } else {
            // Fallback на fixTime
            (location.time - last.fixTime) / 1000.0
        }

        if (elapsedSeconds <= 0) return 0f

        val distance = haversineDistance(
            last.latitude, last.longitude,
            location.latitude, location.longitude
        )

        return (distance / elapsedSeconds).toFloat()
    }
}

/**
 * Расширение: android.location.Location реализует GpsPointInput.
 */
private class LocationAdapter(private val loc: android.location.Location) : GpsPointInput {
    override val accuracy: Float get() = loc.accuracy
    override val speed: Float get() = loc.speed
    override val time: Long get() = loc.time
    override val elapsedRealtimeNanos: Long get() = loc.elapsedRealtimeNanos
    override val isMock: Boolean get() = loc.isFromMockProvider
    override val provider: String? get() = loc.provider
    override val latitude: Double get() = loc.latitude
    override val longitude: Double get() = loc.longitude
}

/**
 * Расширение: TrackPoint реализует GpsPointInput.
 */
private class TrackPointAdapter(private val tp: TrackPoint) : GpsPointInput {
    override val accuracy: Float get() = tp.accuracy
    override val speed: Float get() = tp.rawSpeed
    override val time: Long get() = tp.fixTime
    override val elapsedRealtimeNanos: Long get() = tp.elapsedRealtimeNanos
    override val isMock: Boolean get() = tp.isMock
    override val provider: String? get() = tp.provider
    override val latitude: Double get() = tp.latitude
    override val longitude: Double get() = tp.longitude
}

/**
 * Расширение для android.location.Location — адаптация к GpsPointInput.
 */
fun android.location.Location.asInput(): GpsPointInput = LocationAdapter(this)

/**
 * Расширение для TrackPoint — адаптация к GpsPointInput.
 */
fun TrackPoint.asInput(): GpsPointInput = TrackPointAdapter(this)
