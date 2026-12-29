package com.pandakind.steptrail.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.Date

/**
 * Сущность точки трека в Room.
 * Связь 1:N с WalkEntity через foreignKey.
 *
 * Миграция v1→v2 добавила колонки: fixTime, elapsedRealtimeNanos, receivedAt,
 * provider, isMock, rawSpeed, quality, reasons, usedForDistance.
 */
@Entity(
    tableName = "track_points",
    foreignKeys = [
        ForeignKey(
            entity = WalkEntity::class,
            parentColumns = ["id"],
            childColumns = ["walkId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("walkId")]
)
data class TrackPointEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val walkId: Long,
    val latitude: Double,
    val longitude: Double,
    val accuracy: Float,
    val timestamp: Date,
    val speed: Float,
    // Новые поля (v1→v2 миграция):
    val fixTime: Long = 0,
    val elapsedRealtimeNanos: Long = 0,
    val receivedAt: Long = 0,
    val provider: String = "",
    val isMock: Boolean = false,
    val rawSpeed: Float = 0f,
    val quality: String = "GOOD",
    val reasons: Int = 0,
    val usedForDistance: Boolean = true
)
