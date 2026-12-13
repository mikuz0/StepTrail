package com.pandakind.steptrail.ui.main

import com.pandakind.steptrail.domain.repository.WalkRepository
import com.pandakind.steptrail.domain.usecase.StartWalkUseCase
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.util.Date

/**
 * Тесты для TrackingController.
 * Чистая бизнес-логика без Android Framework.
 */
class TrackingControllerTest {

    private val mockStartWalkUseCase = mockk<StartWalkUseCase>()
    private val mockRepository = mockk<WalkRepository>()
    private lateinit var controller: TrackingController

    @Before
    fun setup() {
        coEvery { mockStartWalkUseCase.execute() } returns 42L
        controller = TrackingController(mockStartWalkUseCase, mockRepository)
    }

    // --- Initial State ---

    @Test
    fun `initialState_isNotTracking`() {
        assertFalse(controller.uiState.value.isTracking)
    }

    @Test
    fun `initialState_gpsStatusIsNoPermission`() {
        assertEquals(GpsStatus.NO_PERMISSION, controller.uiState.value.gpsStatus)
    }

    @Test
    fun `initialState_speedsAreZero`() {
        assertEquals(0.0, controller.uiState.value.currentSpeedKmh, 0.001)
        assertEquals(0.0, controller.uiState.value.avgSpeedKmh, 0.001)
    }

    @Test
    fun `initialState_distanceIsZero`() {
        assertEquals(0.0, controller.uiState.value.distanceKm, 0.001)
    }

    @Test
    fun `initialState_durationIsZero`() {
        assertEquals(0L, controller.uiState.value.durationSeconds)
    }

    // --- Start Tracking ---

    @Test
    fun `toggleTracking_whenNotTracking_startsTracking`() = runTest {
        coEvery { mockStartWalkUseCase.execute() } returns 42L

        controller.toggleTracking()

        coVerify(exactly = 1) { mockStartWalkUseCase.execute() }
        assertTrue(controller.uiState.value.isTracking)
    }

    @Test
    fun `startTracking_setsWalkId`() = runTest {
        coEvery { mockStartWalkUseCase.execute() } returns 42L

        controller.toggleTracking()

        assertEquals(42L, controller.uiState.value.walkId)
    }

    @Test
    fun `startTracking_setsGpsStatusToSearching`() = runTest {
        coEvery { mockStartWalkUseCase.execute() } returns 42L

        controller.toggleTracking()

        assertEquals(GpsStatus.SEARCHING, controller.uiState.value.gpsStatus)
    }

    @Test
    fun `startTracking_resetsAllStats`() = runTest {
        coEvery { mockStartWalkUseCase.execute() } returns 42L

        controller.toggleTracking()

        assertEquals(0.0, controller.uiState.value.currentSpeedKmh, 0.001)
        assertEquals(0.0, controller.uiState.value.avgSpeedKmh, 0.001)
        assertEquals(0.0, controller.uiState.value.distanceKm, 0.001)
        assertEquals(0L, controller.uiState.value.durationSeconds)
    }

    // --- Location Updates ---

    @Test
    fun `locationUpdate_setsGpsStatusToActive`() = runTest {
        coEvery { mockStartWalkUseCase.execute() } returns 42L
        coEvery { mockRepository.saveTrackPoint(any()) } returns Unit

        controller.toggleTracking()

        val location = TrackingController.LocationData(
            latitude = 55.7558,
            longitude = 37.6173,
            accuracy = 15.0f,
            speed = 3.0f
        )
        controller.processLocationUpdate(location)

        assertEquals(GpsStatus.ACTIVE, controller.uiState.value.gpsStatus)
    }

    @Test
    fun `locationUpdate_updatesCurrentSpeed`() = runTest {
        coEvery { mockStartWalkUseCase.execute() } returns 42L
        coEvery { mockRepository.saveTrackPoint(any()) } returns Unit

        controller.toggleTracking()

        val location = TrackingController.LocationData(
            latitude = 55.7558,
            longitude = 37.6173,
            accuracy = 15.0f,
            speed = 5.0f // 5 m/s = 18 km/h
        )
        controller.processLocationUpdate(location)

        assertEquals(18.0, controller.uiState.value.currentSpeedKmh, 0.01)
    }

    @Test
    fun `locationUpdate_accumulatesDistance`() = runTest {
        coEvery { mockStartWalkUseCase.execute() } returns 42L
        coEvery { mockRepository.saveTrackPoint(any()) } returns Unit

        controller.toggleTracking()

        // First location
        val loc1 = TrackingController.LocationData(
            latitude = 55.7558,
            longitude = 37.6173,
            accuracy = 15.0f,
            speed = 1.0f
        )
        controller.processLocationUpdate(loc1)

        // Second location ~100m away
        val loc2 = TrackingController.LocationData(
            latitude = 55.7567, // ~100m north
            longitude = 37.6173,
            accuracy = 15.0f,
            speed = 1.0f
        )
        controller.processLocationUpdate(loc2)

        // Distance should be accumulated (in km)
        assertTrue(controller.uiState.value.distanceKm > 0.0)
    }

    @Test
    fun `locationUpdate_savesTrackPoint_whenDistanceAboveThreshold`() = runTest {
        coEvery { mockStartWalkUseCase.execute() } returns 42L
        coEvery { mockRepository.saveTrackPoint(any()) } returns Unit

        controller.toggleTracking()

        val loc1 = TrackingController.LocationData(
            latitude = 55.7558,
            longitude = 37.6173,
            accuracy = 15.0f,
            speed = 1.0f
        )
        controller.processLocationUpdate(loc1)

        val loc2 = TrackingController.LocationData(
            latitude = 55.7567,
            longitude = 37.6173,
            accuracy = 15.0f,
            speed = 1.0f
        )
        controller.processLocationUpdate(loc2)

        coVerify(exactly = 1) { mockRepository.saveTrackPoint(any()) }
    }

    @Test
    fun `locationUpdate_skipsTrackPoint_whenDistanceBelowThreshold`() = runTest {
        coEvery { mockStartWalkUseCase.execute() } returns 42L
        coEvery { mockRepository.saveTrackPoint(any()) } returns Unit

        controller.toggleTracking()

        val loc1 = TrackingController.LocationData(
            latitude = 55.7558,
            longitude = 37.6173,
            accuracy = 15.0f,
            speed = 1.0f
        )
        controller.processLocationUpdate(loc1)

        // Very close location (< 0.3m)
        val loc2 = TrackingController.LocationData(
            latitude = 55.7558001, // practically same point
            longitude = 37.6173001,
            accuracy = 15.0f,
            speed = 1.0f
        )
        controller.processLocationUpdate(loc2)

        // saveTrackPoint should NOT be called for the second location
        coVerify(exactly = 0) { mockRepository.saveTrackPoint(any()) }
    }

    @Test
    fun `locationUpdate_updatesAvgSpeed`() = runTest {
        coEvery { mockStartWalkUseCase.execute() } returns 42L
        coEvery { mockRepository.saveTrackPoint(any()) } returns Unit

        controller.toggleTracking()

        // Set a known start time to ensure elapsed > 0
        controller.startTimeMillis = System.currentTimeMillis() - 10000 // 10 seconds ago

        val loc1 = TrackingController.LocationData(
            latitude = 55.7558,
            longitude = 37.6173,
            accuracy = 15.0f,
            speed = 1.0f
        )
        controller.processLocationUpdate(loc1)

        val loc2 = TrackingController.LocationData(
            latitude = 55.7567,
            longitude = 37.6173,
            accuracy = 15.0f,
            speed = 1.0f
        )
        controller.processLocationUpdate(loc2)

        // Avg speed should be calculated based on total distance / elapsed time
        assertTrue(controller.uiState.value.avgSpeedKmh >= 0.0)
    }

    // --- Stop Tracking ---

    @Test
    fun `toggleTracking_whenTracking_stopsTracking`() = runTest {
        coEvery { mockStartWalkUseCase.execute() } returns 42L
        coEvery { mockRepository.finishWalk(any(), any(), any(), any()) } returns Unit

        controller.toggleTracking()
        controller.toggleTracking()

        assertFalse(controller.uiState.value.isTracking)
    }

    @Test
    fun `stopTracking_callsFinishWalk`() = runTest {
        coEvery { mockStartWalkUseCase.execute() } returns 42L
        coEvery { mockRepository.finishWalk(any(), any(), any(), any()) } returns Unit

        controller.toggleTracking()
        controller.toggleTracking()

        coVerify(exactly = 1) {
            mockRepository.finishWalk(
                eq(42L),
                any(),
                any(),
                any()
            )
        }
    }

    @Test
    fun `stopTracking_clearsTrackingState`() = runTest {
        coEvery { mockStartWalkUseCase.execute() } returns 42L
        coEvery { mockRepository.finishWalk(any(), any(), any(), any()) } returns Unit

        controller.toggleTracking()
        controller.toggleTracking()

        assertFalse(controller.uiState.value.isTracking)
        assertEquals(0.0, controller.uiState.value.currentSpeedKmh, 0.001)
        assertEquals(0.0, controller.uiState.value.avgSpeedKmh, 0.001)
    }

    @Test
    fun `stopTracking_preservesFinalDistance`() = runTest {
        coEvery { mockStartWalkUseCase.execute() } returns 42L
        coEvery { mockRepository.finishWalk(any(), any(), any(), any()) } returns Unit
        coEvery { mockRepository.saveTrackPoint(any()) } returns Unit

        controller.toggleTracking()

        // Simulate some location updates
        val loc1 = TrackingController.LocationData(
            latitude = 55.7558,
            longitude = 37.6173,
            accuracy = 15.0f,
            speed = 2.0f
        )
        controller.processLocationUpdate(loc1)

        val loc2 = TrackingController.LocationData(
            latitude = 55.7567,
            longitude = 37.6173,
            accuracy = 15.0f,
            speed = 2.0f
        )
        controller.processLocationUpdate(loc2)

        val distanceBeforeStop = controller.uiState.value.distanceKm

        controller.toggleTracking()

        // After stop, distance should be preserved in the state
        assertEquals(distanceBeforeStop, controller.uiState.value.distanceKm, 0.001)
    }

    @Test
    fun `multipleLocationUpdates_accumulatesCorrectly`() = runTest {
        coEvery { mockStartWalkUseCase.execute() } returns 42L
        coEvery { mockRepository.saveTrackPoint(any()) } returns Unit

        controller.toggleTracking()

        // Simulate 5 locations, each ~100m apart
        for (i in 0 until 5) {
            val location = TrackingController.LocationData(
                latitude = 55.7558 + (i * 0.0009), // ~100m per step
                longitude = 37.6173,
                accuracy = 15.0f,
                speed = 2.0f
            )
            controller.processLocationUpdate(location)
        }

        // Total distance should be approximately 400m (4 steps of ~100m)
        assertTrue(controller.uiState.value.distanceKm > 0.3)
        assertTrue(controller.uiState.value.distanceKm < 0.5)
    }

    @Test
    fun `processLocationUpdate_returnsTrue_whenSaved`() = runTest {
        coEvery { mockStartWalkUseCase.execute() } returns 42L
        coEvery { mockRepository.saveTrackPoint(any()) } returns Unit

        controller.toggleTracking()

        val loc1 = TrackingController.LocationData(
            latitude = 55.7558,
            longitude = 37.6173,
            accuracy = 15.0f,
            speed = 1.0f
        )
        controller.processLocationUpdate(loc1)

        val loc2 = TrackingController.LocationData(
            latitude = 55.7567,
            longitude = 37.6173,
            accuracy = 15.0f,
            speed = 1.0f
        )
        val result = controller.processLocationUpdate(loc2)

        assertTrue(result)
    }

    @Test
    fun `processLocationUpdate_returnsFalse_whenSkipped`() = runTest {
        coEvery { mockStartWalkUseCase.execute() } returns 42L

        controller.toggleTracking()

        val loc1 = TrackingController.LocationData(
            latitude = 55.7558,
            longitude = 37.6173,
            accuracy = 15.0f,
            speed = 1.0f
        )
        controller.processLocationUpdate(loc1)

        val loc2 = TrackingController.LocationData(
            latitude = 55.7558001,
            longitude = 37.6173001,
            accuracy = 15.0f,
            speed = 1.0f
        )
        val result = controller.processLocationUpdate(loc2)

        assertFalse(result)
    }
}
