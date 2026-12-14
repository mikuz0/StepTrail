package com.pandakind.steptrail.domain.usecase

import app.cash.turbine.test
import com.pandakind.steptrail.domain.model.Walk
import com.pandakind.steptrail.domain.repository.WalkRepository
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import java.util.Date

/**
 * Тесты для GetWalkByIdUseCase.
 */
class GetWalkByIdUseCaseTest {

    private val mockRepository = mockk<WalkRepository>()
    private lateinit var useCase: GetWalkByIdUseCase

    @Test
    fun `execute_returnsFlowFromRepository`() = runTest {
        useCase = GetWalkByIdUseCase(mockRepository)
        coEvery { mockRepository.getWalkById(any()) } returns flowOf(null as Walk?)

        useCase.execute(42L).test {
            val result = awaitItem()
            assertNull(result)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `execute_emitsWalkForGivenId`() = runTest {
        useCase = GetWalkByIdUseCase(mockRepository)
        val walk = Walk(
            id = 42L,
            startDate = Date(1700000000000L),
            durationSeconds = 7200,
            distanceMeters = 10000.0,
            avgSpeedMps = 2.0,
            maxSpeedMps = 4.0
        )
        coEvery { mockRepository.getWalkById(42L) } returns flowOf(walk)

        useCase.execute(42L).test {
            val result = awaitItem()
            assertNotNull(result)
            assertEquals(42L, result!!.id)
            assertEquals(10000.0, result.distanceMeters, 0.001)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `execute_returnsNullWhenWalkNotFound`() = runTest {
        useCase = GetWalkByIdUseCase(mockRepository)
        coEvery { mockRepository.getWalkById(999L) } returns flowOf(null as Walk?)

        useCase.execute(999L).test {
            val result = awaitItem()
            assertNull(result)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
