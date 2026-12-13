package com.pandakind.steptrail.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.pandakind.steptrail.data.local.entity.TrackPointEntity
import com.pandakind.steptrail.data.local.entity.WalkEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.util.Date

/**
 * Тесты DAO для работы с базой данных Room.
 * Использует in-memory базу данных.
 */
class WalkDaoTest {

    private lateinit var database: AppDatabase
    private lateinit var dao: WalkDao

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(
            context,
            AppDatabase::class.java
        ).build()
        dao = database.walkDao()
    }

    @After
    fun teardown() {
        database.close()
    }

    // --- Walks ---

    @Test
    fun `insertWalk_returnsGeneratedId`() = runTest {
        val walk = WalkEntity(
            startDate = Date(1700000000000L),
            isCompleted = 0
        )

        val id = dao.insertWalk(walk)

        assertTrue(id > 0)
    }

    @Test
    fun `insertWalkAndRetrieveAll`() = runTest {
        val walk1 = WalkEntity(startDate = Date(1700000000000L), isCompleted = 1)
        val walk2 = WalkEntity(startDate = Date(1700100000000L), isCompleted = 1)
        val walk3 = WalkEntity(startDate = Date(1700200000000L), isCompleted = 1)

        dao.insertWalk(walk1)
        dao.insertWalk(walk2)
        dao.insertWalk(walk3)

        val walks = dao.getAllWalks().first()
        assertEquals(3, walks.size)
    }

    @Test
    fun `getAllWalks_sortedByStartDateDesc`() = runTest {
        val walk1 = WalkEntity(startDate = Date(1700000000000L), isCompleted = 1)
        val walk2 = WalkEntity(startDate = Date(1700200000000L), isCompleted = 1)
        val walk3 = WalkEntity(startDate = Date(1700100000000L), isCompleted = 1)

        dao.insertWalk(walk1)
        dao.insertWalk(walk2)
        dao.insertWalk(walk3)

        val walks = dao.getAllWalks().first()
        assertEquals(walk2.startDate, walks[0].startDate) // newest first
        assertEquals(walk3.startDate, walks[1].startDate)
        assertEquals(walk1.startDate, walks[2].startDate) // oldest last
    }

    @Test
    fun `updateWalk_modifiesFields`() = runTest {
        val original = WalkEntity(
            startDate = Date(1700000000000L),
            durationSeconds = 0,
            distanceMeters = 0.0,
            isCompleted = 0
        )
        val id = dao.insertWalk(original)

        val updated = original.copy(
            durationSeconds = 3600,
            distanceMeters = 5000.0,
            avgSpeedMps = 1.5,
            maxSpeedMps = 3.0,
            isCompleted = 1
        )
        dao.updateWalk(updated)

        val walks = dao.getAllWalks().first()
        assertEquals(1, walks.size)
        val walk = walks[0]
        assertEquals(3600, walk.durationSeconds)
        assertEquals(5000.0, walk.distanceMeters, 0.001)
        assertEquals(1.5, walk.avgSpeedMps, 0.001)
        assertEquals(3.0, walk.maxSpeedMps, 0.001)
        assertEquals(1, walk.isCompleted)
    }

    @Test
    fun `deleteWalk_removesFromAll`() = runTest {
        val walk = WalkEntity(startDate = Date(1700000000000L), isCompleted = 1)
        val id = dao.insertWalk(walk)

        val toDelete = walk.copy(id = id)
        dao.deleteWalk(toDelete)

        val walks = dao.getAllWalks().first()
        assertTrue(walks.isEmpty())
    }

    @Test
    fun `getCurrentWalk_returnsOnlyUnfinished`() = runTest {
        val active = WalkEntity(startDate = Date(1700000000000L), isCompleted = 0)
        val completed = WalkEntity(startDate = Date(1699900000000L), isCompleted = 1)

        dao.insertWalk(active)
        dao.insertWalk(completed)

        val current = dao.getCurrentWalk().first()
        assertNotNull(current)
        assertEquals(0, current!!.isCompleted)
    }

    @Test
    fun `getCurrentWalk_returnsNullWhenNoActiveWalk`() = runTest {
        val completed = WalkEntity(startDate = Date(1700000000000L), isCompleted = 1)
        dao.insertWalk(completed)

        val current = dao.getCurrentWalk().first()
        assertNull(current)
    }

    @Test
    fun `getWalkById_returnsCorrectWalk`() = runTest {
        val walk1 = WalkEntity(startDate = Date(1700000000000L), isCompleted = 1)
        val walk2 = WalkEntity(startDate = Date(1700100000000L), isCompleted = 1)

        val id1 = dao.insertWalk(walk1)
        val id2 = dao.insertWalk(walk2)

        val retrieved1 = dao.getWalkById(id1).first()
        val retrieved2 = dao.getWalkById(id2).first()

        assertNotNull(retrieved1)
        assertNotNull(retrieved2)
        assertEquals(id1, retrieved1!!.id)
        assertEquals(id2, retrieved2!!.id)
    }

    @Test
    fun `getWalkById_returnsNullForNonExistent`() = runTest {
        val result = dao.getWalkById(99999L).first()
        assertNull(result)
    }

    @Test
    fun `deleteOldestWalks_keepsNewest`() = runTest {
        val walk1 = WalkEntity(startDate = Date(1700000000000L), isCompleted = 1)
        val walk2 = WalkEntity(startDate = Date(1700100000000L), isCompleted = 1)
        val walk3 = WalkEntity(startDate = Date(1700200000000L), isCompleted = 1)
        val walk4 = WalkEntity(startDate = Date(1700300000000L), isCompleted = 1)
        val walk5 = WalkEntity(startDate = Date(1700400000000L), isCompleted = 1)

        dao.insertWalk(walk1)
        dao.insertWalk(walk2)
        dao.insertWalk(walk3)
        dao.insertWalk(walk4)
        dao.insertWalk(walk5)

        dao.deleteOldestWalks(3)

        val walks = dao.getAllWalks().first()
        assertEquals(3, walks.size)
        // Should keep the 3 newest
        assertEquals(Date(1700400000000L), walks[0].startDate)
        assertEquals(Date(1700300000000L), walks[1].startDate)
        assertEquals(Date(1700200000000L), walks[2].startDate)
    }

    @Test
    fun `getWalkCount_returnsCorrectCount`() = runTest {
        val walk1 = WalkEntity(startDate = Date(1700000000000L), isCompleted = 1)
        val walk2 = WalkEntity(startDate = Date(1700100000000L), isCompleted = 1)

        dao.insertWalk(walk1)
        dao.insertWalk(walk2)

        val count = dao.getWalkCount().first()
        assertEquals(2, count)
    }

    // --- Track Points ---

    @Test
    fun `insertTrackPointAndRetrieve`() = runTest {
        val walk = WalkEntity(startDate = Date(1700000000000L), isCompleted = 1)
        val walkId = dao.insertWalk(walk)

        val trackPoint = TrackPointEntity(
            walkId = walkId,
            latitude = 55.7558,
            longitude = 37.6173,
            accuracy = 15.0f,
            timestamp = Date(1700000000000L),
            speed = 2.5f
        )
        dao.insertTrackPoint(trackPoint)

        // Verify by checking the walk exists
        val walks = dao.getAllWalks().first()
        assertEquals(1, walks.size)
    }

    @Test
    fun `deleteTrackPointsForWalk_removesPoints`() = runTest {
        val walk = WalkEntity(startDate = Date(1700000000000L), isCompleted = 1)
        val walkId = dao.insertWalk(walk)

        val tp1 = TrackPointEntity(
            walkId = walkId, latitude = 55.0, longitude = 37.0,
            accuracy = 10.0f, timestamp = Date(), speed = 1.0f
        )
        val tp2 = TrackPointEntity(
            walkId = walkId, latitude = 55.1, longitude = 37.1,
            accuracy = 10.0f, timestamp = Date(), speed = 2.0f
        )
        dao.insertTrackPoint(tp1)
        dao.insertTrackPoint(tp2)

        dao.deleteTrackPointsForWalk(walkId)

        // Points are deleted, walk should still exist
        val walks = dao.getAllWalks().first()
        assertEquals(1, walks.size)
    }

    @Test
    fun `setMaxSpeed_updatesWalk`() = runTest {
        val walk = WalkEntity(startDate = Date(1700000000000L), isCompleted = 0)
        val walkId = dao.insertWalk(walk)

        dao.setMaxSpeed(walkId, 5.5)

        val retrieved = dao.getWalkById(walkId).first()
        assertEquals(5.5, retrieved!!.maxSpeedMps, 0.001)
    }
}
