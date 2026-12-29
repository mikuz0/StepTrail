package com.pandakind.steptrail.data.location

import com.pandakind.steptrail.domain.model.PointQuality
import com.pandakind.steptrail.domain.model.PointReason
import com.pandakind.steptrail.domain.model.TrackPoint
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Date

/**
 * Unit-тесты для PointQualityClassifier.
 *
 * Проверяет:
 * - accuracy > 100 → LOW_ACCURACY + not used for distance
 * - distance < 0.3 м → SMALL_STEP
 * - Точная точка → GOOD
 * - Mock → флаг
 * - Скорость из rawSpeed и из Haversine
 * - usedForDistance для разных причин
 */
class PointQualityClassifierTest {

    // Фейковая TrackPoint для тестов (последняя использованная точка)
    private fun makePoint(
        latitude: Double = 55.7558,
        longitude: Double = 37.6173,
        speed: Float = 1.5f,
        elapsedRealtimeNanos: Long = System.nanoTime(),
        fixTime: Long = System.currentTimeMillis()
    ) = TrackPoint(
        walkId = 0L,
        latitude = latitude,
        longitude = longitude,
        accuracy = 10f,
        timestamp = Date(fixTime),
        speed = speed,
        fixTime = fixTime,
        elapsedRealtimeNanos = elapsedRealtimeNanos,
        receivedAt = fixTime,
        provider = "faked",
        isMock = false,
        rawSpeed = speed,
        quality = PointQuality.GOOD,
        reasons = 0,
        usedForDistance = true
    )

    @Test
    fun `accuracyGreaterThan100_returnsLowAccuracyNotUsedForDistance`() {
        // Создаём точку с accuracy > 100
        val lowAccPoint = makePoint(latitude = 55.7558, longitude = 37.6173)
            .copy(accuracy = 150f)

        val result = PointQualityClassifier.classify(lowAccPoint.asInput(), null)

        assertEquals(PointQuality.LOW_ACCURACY, result.quality)
        assertEquals(PointReason.LOW_ACCURACY, result.reasons)
        assertEquals(false, result.usedForDistance)
    }

    @Test
    fun `accuracyLessThanOrEqualTo100_returnsGood`() {
        val point = makePoint(latitude = 55.7558, longitude = 37.6173)
            .copy(accuracy = 50f)
        val result = PointQualityClassifier.classify(point.asInput(), null)

        assertEquals(PointQuality.GOOD, result.quality)
        assertEquals(0, result.reasons)
        assertEquals(true, result.usedForDistance)
    }

    @Test
    fun `distanceLessThan0_3m_returnsSmallStep`() {
        val last = makePoint(latitude = 55.7558, longitude = 37.6173)
        // Точка на расстоянии ~0.2 м (очень близко, меньше 0.3м)
        // 0.000002 градуса ≈ 0.22 м на широте 55°
        val closePoint = makePoint(latitude = 55.755802, longitude = 37.6173)

        val result = PointQualityClassifier.classify(closePoint.asInput(), last)

        assertEquals(PointQuality.SMALL_STEP, result.quality)
        assertEquals(PointReason.SMALL_STEP, result.reasons)
        assertEquals(false, result.usedForDistance)
    }

    @Test
    fun `distanceGreaterThanOrEqualTo0_3m_returnsGoodUsedForDistance`() {
        val last = makePoint(latitude = 55.7558, longitude = 37.6173)
        // Точка на расстоянии ~10 м
        val farPoint = makePoint(latitude = 55.7567, longitude = 37.6173)

        val result = PointQualityClassifier.classify(farPoint.asInput(), last)

        assertEquals(PointQuality.GOOD, result.quality)
        assertEquals(0, result.reasons)
        assertEquals(true, result.usedForDistance)
    }

    @Test
    fun `mockPoint_hasMockFlagButQualityGood`() {
        val mockPoint = makePoint(latitude = 55.7558, longitude = 37.6173)
            .copy(isMock = true)

        val result = PointQualityClassifier.classify(mockPoint.asInput(), null)

        assertEquals(PointQuality.GOOD, result.quality)
        assertEquals(PointReason.MOCK, result.reasons)
        assertEquals(true, result.usedForDistance)
    }

    @Test
    fun `speedFromRawSpeedWhenGreaterThanZero`() {
        val point = makePoint(latitude = 55.7558, longitude = 37.6173)
            .copy(rawSpeed = 5.5f, speed = 5.5f)

        val result = PointQualityClassifier.classify(point.asInput(), null)

        assertEquals(5.5f, result.speed, 0.01f)
    }

    @Test
    fun `accuracyExactly100_returnsGoodBoundary`() {
        val point = makePoint(latitude = 55.7558, longitude = 37.6173)
            .copy(accuracy = 100f)

        val result = PointQualityClassifier.classify(point.asInput(), null)

        assertEquals(PointQuality.GOOD, result.quality)
        assertEquals(0, result.reasons)
        assertEquals(true, result.usedForDistance)
    }

    @Test
    fun `accuracy100_1_returnsLowAccuracyBoundary`() {
        val point = makePoint(latitude = 55.7558, longitude = 37.6173)
            .copy(accuracy = 100.1f)

        val result = PointQualityClassifier.classify(point.asInput(), null)

        assertEquals(PointQuality.LOW_ACCURACY, result.quality)
        assertEquals(PointReason.LOW_ACCURACY, result.reasons)
    }

    @Test
    fun `multipleReasons_lowAccuracyAndMock`() {
        val point = makePoint(latitude = 55.7558, longitude = 37.6173)
            .copy(accuracy = 150f, isMock = true)

        val result = PointQualityClassifier.classify(point.asInput(), null)

        assertEquals(PointReason.LOW_ACCURACY or PointReason.MOCK, result.reasons)
        // LOW_ACCURACY имеет приоритет над MOCK
        assertEquals(PointQuality.LOW_ACCURACY, result.quality)
    }

    @Test
    fun `distanceZero_samePoint_notSmallStep`() {
        val last = makePoint(latitude = 55.7558, longitude = 37.6173)
        val samePoint = makePoint(latitude = 55.7558, longitude = 37.6173)

        val result = PointQualityClassifier.classify(samePoint.asInput(), last)

        // Расстояние = 0, не SMALL_STEP
        assertEquals(PointQuality.GOOD, result.quality)
        assertEquals(0, result.reasons)
    }
}
