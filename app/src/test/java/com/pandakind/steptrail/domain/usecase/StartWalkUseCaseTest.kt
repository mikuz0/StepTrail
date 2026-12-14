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
 * Тесты для StartWalkUseCase.
 */
class StartWalkUseCaseTest {

    private val mockRepository = mockk<WalkRepository>()
    private lateinit var useCase: StartWalkUseCase

    @Test
    fun `execute_delegatesToRepositoryAndReturnsId`() = runTest {
        useCase = StartWalkUseCase(mockRepository)
        coEvery { mockRepository.startWalk() } returns 42L

        val id = useCase.execute()

        assertEquals(42L, id)
    }

    @Test
    fun `execute_returnsDifferentIdsForMultipleCalls`() = runTest {
        useCase = StartWalkUseCase(mockRepository)
        coEvery { mockRepository.startWalk() } returnsMany listOf(1L, 2L, 3L)

        assertEquals(1L, useCase.execute())
        assertEquals(2L, useCase.execute())
        assertEquals(3L, useCase.execute())
    }
}
