package com.pandakind.steptrail.data.repository

import app.cash.turbine.test
import com.pandakind.steptrail.data.local.WalkDao
import com.pandakind.steptrail.data.local.entity.WalkEntity
import com.pandakind.steptrail.domain.model.TrackPoint
import com.pandakind.steptrail.domain.model.Walk
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.util.Date

/**
 * Тесты для WalkRepositoryImpl с моками WalkDao.
 */
class WalkRepositoryImplTest {

    private val mockDao = mockk<WalkDao>(relaxed = true)
    private lateinit var repository: WalkRepositoryImpl

    @Before
    fun setup() {
        repository = WalkRepositoryImpl(mockDao)
    }

    @Test
    fun `startWalk_callsInsertWalk`() = runTest {
        coEvery { mockDao.getCurrentWalk() } returns flowOf(null)
        coEvery { mockDao.insertWalk(any()) } returns 42L

        val id = repository.startWalk()

        assertEquals(42L, id)
        coVerify(exactly = 1) { mockDao.insertWalk(any()) }
    }

    @Test
    fun `startWalk_completesExistingActiveWalk`() = runTest {
        val existingWalk = WalkEntity(
            id = 1L,
            startDate = Date(),
            isCompleted = 0
        )
        coEvery { mockDao.getCurrentWalk() } returns flowOf(existingWalk)
        coEvery { mockDao.updateWalk(any()) } returns Unit
        coEvery { mockDao.insertWalk(any()) } returns 42L

        repository.startWalk()

        // Теперь: updateWalk(existingWalk.copy(isCompleted=1)) + insertWalk
        coVerify(exactly = 1) { mockDao.updateWalk(match { it.id == 1L && it.isCompleted == 1 }) }
        coVerify(exactly = 1) { mockDao.insertWalk(any()) }
    }

    @Test
    fun `startWalk_noUpdateWhenNoActiveWalk`() = runTest {
        coEvery { mockDao.getCurrentWalk() } returns flowOf(null)
        coEvery { mockDao.insertWalk(any()) } returns 42L

        repository.startWalk()

        coVerify(exactly = 0) { mockDao.updateWalk(any()) }
    }

    @Test
    fun `stopWalk_callsUpdateWalkWithCompleted`() = runTest {
        val walk = WalkEntity(
            id = 1L,
            startDate = Date(),
            durationSeconds = 100,
            distanceMeters = 500.0,
            isCompleted = 0
        )
        coEvery { mockDao.getWalkById(1L) } returns flowOf(walk)

        repository.stopWalk(1L)

        coVerify(exactly = 1) { mockDao.updateWalk(match { it.isCompleted == 1 && it.id == 1L }) }
    }

    @Test
    fun `stopWalk_doesNothingWhenWalkNotFound`() = runTest {
        coEvery { mockDao.getWalkById(999L) } returns flowOf(null)

        repository.stopWalk(999L)

        coVerify(exactly = 0) { mockDao.updateWalk(any()) }
        coVerify(exactly = 0) { mockDao.deleteOldestWalks(any()) }
    }

    @Test
    fun `finishWalk_updatesWalkFields`() = runTest {
        val walk = WalkEntity(
            id = 1L,
            startDate = Date(),
            isCompleted = 0
        )
        coEvery { mockDao.getWalkById(1L) } returns flowOf(walk)

        repository.finishWalk(
            walkId = 1L,
            durationSeconds = 3600,
            distanceMeters = 5000.0,
            avgSpeedMps = 1.5
        )

        coVerify(exactly = 1) {
            mockDao.updateWalk(match {
                it.id == 1L &&
                it.durationSeconds == 3600L &&
                it.distanceMeters == 5000.0 &&
                it.avgSpeedMps == 1.5 &&
                it.isCompleted == 1
            })
        }
    }

    @Test
    fun `finishWalk_callsDeleteOldestWalks`() = runTest {
        val walk = WalkEntity(id = 1L, startDate = Date(), isCompleted = 0)
        coEvery { mockDao.getWalkById(1L) } returns flowOf(walk)

        repository.finishWalk(1L, 3600, 5000.0, 1.5)

        coVerify(exactly = 1) { mockDao.deleteOldestWalks(10) }
    }

    @Test
    fun `updateMaxSpeed_callsSetMaxSpeed`() = runTest {
        repository.updateMaxSpeed(1L, 5.5)

        coVerify(exactly = 1) { mockDao.setMaxSpeed(1L, 5.5) }
    }

    @Test
    fun `saveTrackPoint_callsInsertTrackPoint`() = runTest {
        val trackPoint = TrackPoint(
            walkId = 1L,
            latitude = 55.7558,
            longitude = 37.6173,
            accuracy = 15.0f,
            timestamp = Date(),
            speed = 2.5f,
            // Новые поля v2:
            fixTime = System.currentTimeMillis(),
            elapsedRealtimeNanos = System.nanoTime(),
            receivedAt = System.currentTimeMillis(),
            provider = "gps",
            isMock = false,
            rawSpeed = 2.5f,
            quality = com.pandakind.steptrail.domain.model.PointQuality.GOOD,
            reasons = 0,
            usedForDistance = true
        )

        repository.saveTrackPoint(trackPoint)

        coVerify(exactly = 1) { mockDao.insertTrackPoint(any()) }
    }

    @Test
    fun `saveTrackPoints_callsInsertTrackPoints`() = runTest {
        val trackPoints = listOf(
            TrackPoint(
                walkId = 1L,
                latitude = 55.7558,
                longitude = 37.6173,
                accuracy = 15.0f,
                timestamp = Date(),
                speed = 2.5f
            ),
            TrackPoint(
                walkId = 1L,
                latitude = 55.7560,
                longitude = 37.6175,
                accuracy = 12.0f,
                timestamp = Date(),
                speed = 2.8f
            )
        )

        repository.saveTrackPoints(trackPoints)

        coVerify(exactly = 1) { mockDao.insertTrackPoints(any()) }
    }

    @Test
    fun `saveTrackPoints_emptyList_doesNothing`() = runTest {
        repository.saveTrackPoints(emptyList())

        coVerify(exactly = 0) { mockDao.insertTrackPoints(any()) }
    }

    @Test
    fun `getWalks_filtersCompletedAndMapsToDomain`() = runTest {
        val completedWalk = WalkEntity(
            id = 1L,
            startDate = Date(1700000000000L),
            durationSeconds = 3600,
            distanceMeters = 5000.0,
            avgSpeedMps = 1.5,
            maxSpeedMps = 3.0,
            isCompleted = 1
        )
        val activeWalk = WalkEntity(
            id = 2L,
            startDate = Date(1700100000000L),
            isCompleted = 0
        )
        coEvery { mockDao.getAllWalks() } returns flowOf(listOf(completedWalk, activeWalk))

        repository.getWalks().test {
            val result = awaitItem()
            assertEquals(1, result.size)
            assertEquals(1L, result[0].id)
            assertEquals(5000.0, result[0].distanceMeters, 0.001)
            assertEquals(3600, result[0].durationSeconds)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `getWalks_returnsEmptyWhenNoWalks`() = runTest {
        coEvery { mockDao.getAllWalks() } returns flowOf(emptyList())

        repository.getWalks().test {
            val result = awaitItem()
            assertTrue(result.isEmpty())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `getCurrentWalk_mapsEntityToDomain`() = runTest {
        val walk = WalkEntity(
            id = 1L,
            startDate = Date(1700000000000L),
            isCompleted = 0
        )
        coEvery { mockDao.getCurrentWalk() } returns flowOf(walk)

        repository.getCurrentWalk().test {
            val result = awaitItem()
            assertNotNull(result)
            assertEquals(1L, result!!.id)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `getCurrentWalk_returnsNullWhenNoActiveWalk`() = runTest {
        coEvery { mockDao.getCurrentWalk() } returns flowOf(null)

        repository.getCurrentWalk().test {
            val result = awaitItem()
            assertNull(result)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `getWalkById_mapsEntityToDomain`() = runTest {
        val walk = WalkEntity(
            id = 42L,
            startDate = Date(1700000000000L),
            durationSeconds = 1800,
            distanceMeters = 2500.0,
            avgSpeedMps = 1.25,
            maxSpeedMps = 2.8,
            isCompleted = 1
        )
        coEvery { mockDao.getWalkById(42L) } returns flowOf(walk)

        repository.getWalkById(42L).test {
            val result = awaitItem()
            assertNotNull(result)
            assertEquals(42L, result!!.id)
            assertEquals(2500.0, result.distanceMeters, 0.001)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `getWalkById_returnsNullWhenNotFound`() = runTest {
        coEvery { mockDao.getWalkById(999L) } returns flowOf(null)

        repository.getWalkById(999L).test {
            val result = awaitItem()
            assertNull(result)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
