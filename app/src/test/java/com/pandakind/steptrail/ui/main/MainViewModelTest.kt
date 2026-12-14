package com.pandakind.steptrail.ui.main

import android.content.Context
import com.pandakind.steptrail.data.location.LocationTracker
import com.pandakind.steptrail.domain.repository.WalkRepository
import com.pandakind.steptrail.domain.usecase.StartWalkUseCase
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.*
import org.junit.Test

/**
 * Тесты для MainViewModel.
 * Тестирует взаимодействие ViewModel с TrackingController.
 */
class MainViewModelTest {

    private val mockContext = mockk<Context>(relaxed = true)
    private val mockStartWalkUseCase = mockk<StartWalkUseCase>()
    private val mockRepository = mockk<WalkRepository>()
    private val mockLocationTracker = mockk<LocationTracker>()

    private fun createViewModel(): MainViewModel {
        return MainViewModel(
            context = mockContext,
            startWalkUseCase = mockStartWalkUseCase,
            repository = mockRepository,
            locationTracker = mockLocationTracker
        )
    }

    @Test
    fun `uiState_exposesControllerState`() {
        val viewModel = createViewModel()

        // uiState should be the same as TrackingController's uiState
        assertNotNull(viewModel.uiState)
    }

    @Test
    fun `uiState_initialState_isNotTracking`() {
        val viewModel = createViewModel()

        assertFalse(viewModel.uiState.value.isTracking)
    }

    @Test
    fun `uiState_initialState_gpsStatusIsNoPermission`() {
        val viewModel = createViewModel()

        assertEquals(GpsStatus.NO_PERMISSION, viewModel.uiState.value.gpsStatus)
    }

    @Test
    fun `uiState_initialState_walkIdIsZero`() {
        val viewModel = createViewModel()

        assertEquals(0L, viewModel.uiState.value.walkId)
    }

    @Test
    fun `uiState_initialState_speedsAreZero`() {
        val viewModel = createViewModel()

        assertEquals(0.0, viewModel.uiState.value.currentSpeedKmh, 0.001)
        assertEquals(0.0, viewModel.uiState.value.avgSpeedKmh, 0.001)
    }

    @Test
    fun `uiState_initialState_distanceIsZero`() {
        val viewModel = createViewModel()

        assertEquals(0.0, viewModel.uiState.value.distanceKm, 0.001)
    }

    @Test
    fun `uiState_initialState_durationIsZero`() {
        val viewModel = createViewModel()

        assertEquals(0L, viewModel.uiState.value.durationSeconds)
    }
}
