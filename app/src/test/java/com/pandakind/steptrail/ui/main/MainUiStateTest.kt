package com.pandakind.steptrail.ui.main

import org.junit.Assert.*
import org.junit.Test

/**
 * Тесты для MainUiState и GpsStatus.
 */
class MainUiStateTest {

    @Test
    fun `defaultValues_areCorrect`() {
        val state = MainUiState()

        assertFalse(state.isTracking)
        assertEquals(0.0, state.currentSpeedKmh, 0.001)
        assertEquals(0.0, state.avgSpeedKmh, 0.001)
        assertEquals(0.0, state.distanceKm, 0.001)
        assertEquals(0L, state.durationSeconds)
        assertEquals(GpsStatus.NO_PERMISSION, state.gpsStatus)
        assertEquals(0L, state.walkId)
    }

    @Test
    fun `copy_updatesOnlySpecifiedFields`() {
        val original = MainUiState(
            isTracking = true,
            walkId = 42L,
            currentSpeedKmh = 12.5,
            avgSpeedKmh = 8.0,
            distanceKm = 1.5,
            durationSeconds = 3600,
            gpsStatus = GpsStatus.ACTIVE
        )

        val updated = original.copy(currentSpeedKmh = 5.0)

        // Updated field
        assertEquals(5.0, updated.currentSpeedKmh, 0.001)
        // Preserved fields
        assertTrue(updated.isTracking)
        assertEquals(42L, updated.walkId)
        assertEquals(8.0, updated.avgSpeedKmh, 0.001)
        assertEquals(1.5, updated.distanceKm, 0.001)
        assertEquals(3600L, updated.durationSeconds)
        assertEquals(GpsStatus.ACTIVE, updated.gpsStatus)
    }

    @Test
    fun `copy_allFields_updated`() {
        val original = MainUiState()
        val updated = original.copy(
            isTracking = true,
            currentSpeedKmh = 10.0,
            avgSpeedKmh = 5.0,
            distanceKm = 2.0,
            durationSeconds = 1800,
            gpsStatus = GpsStatus.SEARCHING,
            walkId = 99L
        )

        assertTrue(updated.isTracking)
        assertEquals(10.0, updated.currentSpeedKmh, 0.001)
        assertEquals(5.0, updated.avgSpeedKmh, 0.001)
        assertEquals(2.0, updated.distanceKm, 0.001)
        assertEquals(1800L, updated.durationSeconds)
        assertEquals(GpsStatus.SEARCHING, updated.gpsStatus)
        assertEquals(99L, updated.walkId)
    }

    @Test
    fun `copy_partial_updates_works`() {
        val state = MainUiState(isTracking = true, walkId = 1L)

        val onlySpeed = state.copy(currentSpeedKmh = 3.0)
        assertTrue(onlySpeed.isTracking)
        assertEquals(1L, onlySpeed.walkId)
        assertEquals(3.0, onlySpeed.currentSpeedKmh, 0.001)

        val onlyDistance = state.copy(distanceKm = 0.5)
        assertTrue(onlyDistance.isTracking)
        assertEquals(1L, onlyDistance.walkId)
        assertEquals(0.5, onlyDistance.distanceKm, 0.001)
    }

    @Test
    fun `gpsStatus_hasWeakSignalOption`() {
        // Проверяем что WEAK_SIGNAL существует и используется
        val state = MainUiState(gpsStatus = GpsStatus.WEAK_SIGNAL)
        assertEquals(GpsStatus.WEAK_SIGNAL, state.gpsStatus)
    }

    @Test
    fun `allGpsStatusValues_exist`() {
        // Проверяем что все значения GpsStatus существуют
        assertSame(GpsStatus.NO_PERMISSION, GpsStatus.values()[0])
        assertSame(GpsStatus.SEARCHING, GpsStatus.values()[1])
        assertSame(GpsStatus.WEAK_SIGNAL, GpsStatus.values()[2])
        assertSame(GpsStatus.ACTIVE, GpsStatus.values()[3])
    }
}
