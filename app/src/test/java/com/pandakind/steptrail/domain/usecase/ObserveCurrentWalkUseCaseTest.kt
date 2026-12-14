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
 * Тесты для ObserveCurrentWalkUseCase.
 */
class ObserveCurrentWalkUseCaseTest {

    private val mockRepository = mockk<WalkRepository>()
    private lateinit var useCase: ObserveCurrentWalkUseCase

    @Test
    fun `execute_returnsFlowFromRepository`() = runTest {
        useCase = ObserveCurrentWalkUseCase(mockRepository)
        coEvery { mockRepository.getCurrentWalk() } returns flowOf(null as Walk?)

        useCase.execute().test {
            val result = awaitItem()
            assertNull(result)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `execute_emitsActiveWalk`() = runTest {
        useCase = ObserveCurrentWalkUseCase(mockRepository)
        val walk = Walk(
            id = 1L,
            startDate = Date(),
            durationSeconds = 100,
            distanceMeters = 500.0,
            avgSpeedMps = 1.0,
            maxSpeedMps = 2.0
        )
        coEvery { mockRepository.getCurrentWalk() } returns flowOf(walk)

        useCase.execute().test {
            val result = awaitItem()
            assertNotNull(result)
            assertEquals(1L, result!!.id)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
