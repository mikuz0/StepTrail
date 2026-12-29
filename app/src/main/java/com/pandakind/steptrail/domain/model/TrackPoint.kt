package com.pandakind.steptrail.domain.model

import java.util.Date

/**
 * Точка трека — GPS-координата, записанная во время прогулки.
 *
 * Все поля сохраняются целиком — никакие данные не отбрасываются.
 * Фильтрация применяется только как разметка качества.
 */
data class TrackPoint(
    val walkId: Long,
    val latitude: Double,
    val longitude: Double,
    val accuracy: Float,
    val timestamp: Date,
    val speed: Float,
    // Новые поля (для миграции v1→v2):
    val fixTime: Long = 0L,                    // location.time — время фиксации спутником
    val elapsedRealtimeNanos: Long = 0L,        // location.elapsedRealtimeNanos — монотонное время
    val receivedAt: Long = 0L,                  // System.currentTimeMillis() — время получения в приложении
    val provider: String = "",                  // location.provider
    val isMock: Boolean = false,                // location.isFromMockProvider
    val rawSpeed: Float = 0f,                   // location.speed как пришло от системы
    val quality: PointQuality = PointQuality.GOOD,
    val reasons: Int = 0,                       // битовая маска PointReason
    val usedForDistance: Boolean = true         // участвует ли в расчёте дистанции
)
