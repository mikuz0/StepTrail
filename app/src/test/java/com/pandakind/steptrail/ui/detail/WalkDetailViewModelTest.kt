package com.pandakind.steptrail.ui.detail

import com.pandakind.steptrail.domain.model.Walk
import com.pandakind.steptrail.domain.usecase.GetWalkByIdUseCase
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.util.Date

/**
 * Тесты для WalkDetailViewModel.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class WalkDetailViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun teardown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `walk_initialValue_isNull`() {
        val mockUseCase = mockk<GetWalkByIdUseCase>()
        val viewModel = WalkDetailViewModel(mockUseCase)
        assertNull(viewModel.walk.value)
    }

    @Test
    fun `loadWalk_setsWalkFromUseCase`() = runTest {
        val walk = Walk(
            id = 42L,
            startDate = Date(1700000000000L),
            durationSeconds = 3600,
            distanceMeters = 5000.0,
            avgSpeedMps = 1.5,
            maxSpeedMps = 3.0
        )

        val mockUseCase = mockk<GetWalkByIdUseCase>()
        every { mockUseCase.execute(42L) } returns kotlinx.coroutines.flow.flowOf(walk)

        val viewModel = WalkDetailViewModel(mockUseCase)
        viewModel.loadWalk(42L)

        // With UnconfinedTestDispatcher, the emission is synchronous
        assertEquals(walk, viewModel.walk.value)
    }

    @Test
    fun `loadWalk_handlesNull`() = runTest {
        val mockUseCase = mockk<GetWalkByIdUseCase>()
        every { mockUseCase.execute(999L) } returns kotlinx.coroutines.flow.flowOf(null as Walk?)

        val viewModel = WalkDetailViewModel(mockUseCase)
        viewModel.loadWalk(999L)

        assertNull(viewModel.walk.value)
    }

    @Test
    fun `loadWalk_handlesError_emitsNull`() = runTest {
        val mockUseCase = mockk<GetWalkByIdUseCase>()
        val errorFlow = kotlinx.coroutines.flow.flow<Walk?> {
            throw RuntimeException("Walk not found")
        }
        every { mockUseCase.execute(999L) } returns errorFlow

        val viewModel = WalkDetailViewModel(mockUseCase)
        viewModel.loadWalk(999L)

        // The catch block in loadWalk should catch the exception and emit null
        assertNull(viewModel.walk.value)
    }

    @Test
    fun `loadWalk_setsCorrectWalkData`() = runTest {
        val walk = Walk(
            id = 100L,
            startDate = Date(1700000000000L),
            durationSeconds = 7200,
            distanceMeters = 10000.0,
            avgSpeedMps = 2.0,
            maxSpeedMps = 5.0
        )

        val mockUseCase = mockk<GetWalkByIdUseCase>()
        every { mockUseCase.execute(100L) } returns kotlinx.coroutines.flow.flowOf(walk)

        val viewModel = WalkDetailViewModel(mockUseCase)
        viewModel.loadWalk(100L)

        assertEquals(walk, viewModel.walk.value)
    }
}
