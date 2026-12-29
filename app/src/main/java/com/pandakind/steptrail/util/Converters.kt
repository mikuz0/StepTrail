package com.pandakind.steptrail.util

import com.pandakind.steptrail.data.local.converters.PointQualityConverter
import com.pandakind.steptrail.data.local.entity.TrackPointEntity
import com.pandakind.steptrail.data.local.entity.WalkEntity
import com.pandakind.steptrail.domain.model.PointQuality
import com.pandakind.steptrail.domain.model.TrackPoint
import com.pandakind.steptrail.domain.model.Walk

/**
 * Преобразует TrackPointEntity в доменную модель TrackPoint.
 */
fun TrackPointEntity.toDomain(): TrackPoint {
    return TrackPoint(
        walkId = walkId,
        latitude = latitude,
        longitude = longitude,
        accuracy = accuracy,
        timestamp = timestamp,
        speed = speed,
        fixTime = fixTime,
        elapsedRealtimeNanos = elapsedRealtimeNanos,
        receivedAt = receivedAt,
        provider = provider,
        isMock = isMock,
        rawSpeed = rawSpeed,
        quality = PointQualityConverter.fromString(quality),
        reasons = reasons,
        usedForDistance = usedForDistance
    )
}

/**
 * Преобразует доменную модель TrackPoint в сущность TrackPointEntity.
 */
fun TrackPoint.toEntity(): TrackPointEntity {
    return TrackPointEntity(
        walkId = walkId,
        latitude = latitude,
        longitude = longitude,
        accuracy = accuracy,
        timestamp = timestamp,
        speed = speed,
        fixTime = fixTime,
        elapsedRealtimeNanos = elapsedRealtimeNanos,
        receivedAt = receivedAt,
        provider = provider,
        isMock = isMock,
        rawSpeed = rawSpeed,
        quality = PointQualityConverter.toString(quality),
        reasons = reasons,
        usedForDistance = usedForDistance
    )
}

/**
 * Преобразует WalkEntity в доменную модель Walk.
 */
fun WalkEntity.toDomain(): Walk {
    return Walk(
        id = id,
        startDate = startDate,
        durationSeconds = durationSeconds,
        distanceMeters = distanceMeters,
        avgSpeedMps = avgSpeedMps,
        maxSpeedMps = maxSpeedMps
    )
}
