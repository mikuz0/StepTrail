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
 * Тесты для GetWalksUseCase.
 */
class GetWalksUseCaseTest {

    private val mockRepository = mockk<WalkRepository>()
    private lateinit var useCase: GetWalksUseCase

    @Test
    fun `execute_returnsFlowFromRepository`() = runTest {
        useCase = GetWalksUseCase(mockRepository)
        coEvery { mockRepository.getWalks() } returns flowOf(emptyList())

        useCase.execute().test {
            val result = awaitItem()
            assertTrue(result.isEmpty())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `execute_emitsWalkListFromRepository`() = runTest {
        useCase = GetWalksUseCase(mockRepository)
        val walk = Walk(
            id = 1L,
            startDate = Date(1700000000000L),
            durationSeconds = 3600,
            distanceMeters = 5000.0,
            avgSpeedMps = 1.5,
            maxSpeedMps = 3.0
        )
        coEvery { mockRepository.getWalks() } returns flowOf(listOf(walk))

        useCase.execute().test {
            val result = awaitItem()
            assertEquals(1, result.size)
            assertEquals(1L, result[0].id)
            assertEquals(5000.0, result[0].distanceMeters, 0.001)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
