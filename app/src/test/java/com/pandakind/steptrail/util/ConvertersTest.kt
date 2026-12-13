package com.pandakind.steptrail.util

import com.pandakind.steptrail.data.local.entity.TrackPointEntity
import com.pandakind.steptrail.data.local.entity.WalkEntity
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Date

/**
 * Тесты для конвертеров Entity <-> Domain.
 */
class ConvertersTest {

    @Test
    fun `WalkEntity_toDomain_preservesAllFields`() {
        val entity = WalkEntity(
            id = 42L,
            startDate = Date(1700000000000L),
            durationSeconds = 3600,
            distanceMeters = 5000.0,
            avgSpeedMps = 1.5,
            maxSpeedMps = 3.2,
            isCompleted = 1
        )

        val domain = entity.toDomain()

        assertEquals(entity.id, domain.id)
        assertEquals(entity.startDate, domain.startDate)
        assertEquals(entity.durationSeconds, domain.durationSeconds)
        assertEquals(entity.distanceMeters, domain.distanceMeters, 0.001)
        assertEquals(entity.avgSpeedMps, domain.avgSpeedMps, 0.001)
        assertEquals(entity.maxSpeedMps, domain.maxSpeedMps, 0.001)
    }

    @Test
    fun `WalkEntity_toDomain_preservesAllFields_withAllValues`() {
        val entity = WalkEntity(
            id = 99L,
            startDate = Date(1699000000000L),
            durationSeconds = 7200,
            distanceMeters = 10000.0,
            avgSpeedMps = 2.0,
            maxSpeedMps = 5.5,
            isCompleted = 1
        )

        val domain = entity.toDomain()

        assertEquals(99L, domain.id)
        assertEquals(1699000000000L, domain.startDate.time)
        assertEquals(7200, domain.durationSeconds)
        assertEquals(10000.0, domain.distanceMeters, 0.001)
        assertEquals(2.0, domain.avgSpeedMps, 0.001)
        assertEquals(5.5, domain.maxSpeedMps, 0.001)
    }

    @Test
    fun `TrackPointEntity_toDomain_preservesAllFields`() {
        val entity = TrackPointEntity(
            id = 1L,
            walkId = 42L,
            latitude = 55.7558,
            longitude = 37.6173,
            accuracy = 15.0f,
            timestamp = Date(1700000000000L),
            speed = 2.5f
        )

        val domain = entity.toDomain()

        assertEquals(entity.walkId, domain.walkId)
        assertEquals(entity.latitude, domain.latitude, 0.001)
        assertEquals(entity.longitude, domain.longitude, 0.001)
        assertEquals(entity.accuracy, domain.accuracy, 0.001f)
        assertEquals(entity.timestamp, domain.timestamp)
        assertEquals(entity.speed, domain.speed, 0.001f)
    }

    @Test
    fun `TrackPoint_toDomain_toEntity_roundTrip`() {
        val original = TrackPointEntity(
            id = 5L,
            walkId = 10L,
            latitude = 55.0,
            longitude = 37.0,
            accuracy = 20.0f,
            timestamp = Date(1700000000000L),
            speed = 1.5f
        )

        val domain = original.toDomain()
        val restored = domain.toEntity()

        assertEquals(original.walkId, restored.walkId)
        assertEquals(original.latitude, restored.latitude, 0.001)
        assertEquals(original.longitude, restored.longitude, 0.001)
        assertEquals(original.accuracy, restored.accuracy, 0.001f)
        assertEquals(original.timestamp, restored.timestamp)
        assertEquals(original.speed, restored.speed, 0.001f)
    }
}
