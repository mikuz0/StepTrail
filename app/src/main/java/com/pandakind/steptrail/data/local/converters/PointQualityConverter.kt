package com.pandakind.steptrail.data.local.converters

import com.pandakind.steptrail.domain.model.PointQuality

/**
 * Конвертер для Room: PointQuality ↔ String.
 * Хранит в БД как текстовое представление enum.
 */
object PointQualityConverter {

    fun fromString(value: String?): PointQuality {
        return value?.let { PointQuality.valueOf(it) } ?: PointQuality.GOOD
    }

    fun toString(quality: PointQuality): String {
        return quality.name
    }
}
