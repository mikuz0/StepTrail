package com.pandakind.steptrail.domain.model

/**
 * Основное качество GPS-точки.
 */
enum class PointQuality {
    /** Хорошая точка, используется для расчёта дистанции */
    GOOD,
    /** Низкая точность GPS (accuracy > 100 м) */
    LOW_ACCURACY,
    /** Слишком маленький шаг (< 0.3 м от последней использованной точки) */
    SMALL_STEP,
    /** Устаревший фикс (последнее обновление > 30 с назад) */
    STALE,
    /** Дубликат (та же точка, что и предыдущая) */
    DUPLICATE
}

/**
 * Битовая маска причин качества точки.
 * Точка может иметь несколько причин одновременно.
 */
object PointReason {
    const val LOW_ACCURACY = 1 shl 0
    const val SMALL_STEP = 1 shl 1
    const val STALE = 1 shl 2
    const val DUPLICATE = 1 shl 3
    const val MOCK = 1 shl 4
}
