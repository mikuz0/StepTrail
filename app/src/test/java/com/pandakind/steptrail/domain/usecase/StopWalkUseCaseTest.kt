package com.pandakind.steptrail.domain.usecase

import com.pandakind.steptrail.domain.repository.WalkRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test

/**
 * Тесты для StopWalkUseCase.
 */
class StopWalkUseCaseTest {

    private val mockRepository = mockk<WalkRepository>()
    private lateinit var useCase: StopWalkUseCase

    @Test
    fun `execute_delegatesToRepositoryWithCorrectId`() = runTest {
        useCase = StopWalkUseCase(mockRepository)
        coEvery { mockRepository.stopWalk(any()) } returns Unit

        useCase.execute(42L)

        coVerify(exactly = 1) { mockRepository.stopWalk(42L) }
    }

    @Test
    fun `execute_delegatesToRepositoryWithDifferentIds`() = runTest {
        useCase = StopWalkUseCase(mockRepository)
        coEvery { mockRepository.stopWalk(any()) } returns Unit

        useCase.execute(1L)
        useCase.execute(100L)
        useCase.execute(999L)

        coVerify(exactly = 1) { mockRepository.stopWalk(1L) }
        coVerify(exactly = 1) { mockRepository.stopWalk(100L) }
        coVerify(exactly = 1) { mockRepository.stopWalk(999L) }
    }
}
