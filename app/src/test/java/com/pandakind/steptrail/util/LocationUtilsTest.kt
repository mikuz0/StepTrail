package com.pandakind.steptrail.util

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Тесты для утилит геолокации: haversineDistance и calculateSpeed.
 */
class LocationUtilsTest {

    @Test
    fun `samePoint_returnsZeroDistance`() {
        val distance = haversineDistance(55.7558, 37.6173, 55.7558, 37.6173)
        assertEquals(0.0, distance, 0.001)
    }

    @Test
    fun `moscowToStPetersburg_returnsApprox633km`() {
        val distance = haversineDistance(55.7558, 37.6173, 59.9343, 30.3351)
        // Реальное расстояние ~633 км по прямой
        assertEquals(633_000.0, distance, 5_000.0)
    }

    @Test
    fun `northPoleToEquator_returnsApprox10000km`() {
        val distance = haversineDistance(90.0, 0.0, 0.0, 0.0)
        // Половина меридиана ≈ 20 000 км, четверть ≈ 10 000 км
        assertEquals(10_000_000.0, distance, 100_000.0)
    }

    @Test
    fun `calculateSpeed_normalValues_returnsCorrectSpeed`() {
        val speed = calculateSpeed(1000.0, 100)
        assertEquals(10.0, speed, 0.001)
    }

    @Test
    fun `calculateSpeed_zeroDuration_returnsZero`() {
        val speed = calculateSpeed(500.0, 0)
        assertEquals(0.0, speed, 0.001)
    }

    @Test
    fun `calculateSpeed_negativeDuration_returnsZero`() {
        val speed = calculateSpeed(500.0, -1)
        assertEquals(0.0, speed, 0.001)
    }

    @Test
    fun `haversineDistance_smallMovement_returnsSmallDistance`() {
        // Двигаемся на ~100 метров (очень маленькое изменение координат)
        val distance = haversineDistance(55.7558, 37.6173, 55.7567, 37.6173)
        // 0.0009 градусов широты ≈ 100 метров
        assertEquals(100.0, distance, 10.0)
    }

    @Test
    fun `calculateSpeed_largeValues_returnsCorrectSpeed`() {
        val speed = calculateSpeed(100_000.0, 1000)
        assertEquals(100.0, speed, 0.001)
    }
}
