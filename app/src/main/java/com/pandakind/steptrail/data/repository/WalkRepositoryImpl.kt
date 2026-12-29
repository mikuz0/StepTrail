package com.pandakind.steptrail.data.repository

import com.pandakind.steptrail.data.local.WalkDao
import com.pandakind.steptrail.data.local.QualityCount
import com.pandakind.steptrail.data.local.entity.WalkEntity
import com.pandakind.steptrail.domain.model.TrackPoint
import com.pandakind.steptrail.domain.model.Walk
import com.pandakind.steptrail.domain.repository.WalkRepository
import com.pandakind.steptrail.util.haversineDistance
import com.pandakind.steptrail.util.toDomain
import com.pandakind.steptrail.util.toEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.Date

/**
 * Реализация репозитория прогулок на основе Room.
 */
class WalkRepositoryImpl(
    private val dao: WalkDao
) : WalkRepository {

    override suspend fun startWalk(): Long {
        // Не удаляем молча активную прогулку — просто создаём новую.
        // Если активная была, пользователь должен её сначала остановить.
        // ON_CONFLICT_IGNORE в insertWalk предотвратит дублирование.
        val existing = dao.getCurrentWalk().first()
        existing?.let {
            // Если есть незавершённая прогулка, завершаем её принудительно
            dao.updateWalk(it.copy(isCompleted = 1))
        }

        return dao.insertWalk(
            WalkEntity(
                startDate = Date(),
                durationSeconds = 0,
                distanceMeters = 0.0,
                avgSpeedMps = 0.0,
                maxSpeedMps = 0.0,
                isCompleted = 0
            )
        ).takeIf { it != -1L }
            ?: dao.getCurrentWalk().first()?.id ?: 0L
    }

    override suspend fun stopWalk(walkId: Long) {
        val walk = dao.getWalkById(walkId).first() ?: return
        dao.updateWalk(walk.copy(isCompleted = 1))
    }

    override suspend fun finishWalk(
        walkId: Long,
        durationSeconds: Long,
        distanceMeters: Double,
        avgSpeedMps: Double
    ) {
        val walk = dao.getWalkById(walkId).first() ?: return
        dao.updateWalk(walk.copy(
            durationSeconds = durationSeconds,
            distanceMeters = distanceMeters,
            avgSpeedMps = avgSpeedMps,
            isCompleted = 1
        ))
        // Ротация старых прогулок — не более 10 записей
        dao.deleteOldestWalks(10)
    }

    override suspend fun updateMaxSpeed(walkId: Long, maxSpeedMps: Double) {
        dao.setMaxSpeed(walkId, maxSpeedMps)
    }

    override suspend fun saveTrackPoint(trackPoint: TrackPoint) {
        dao.insertTrackPoint(trackPoint.toEntity())
    }

    /**
     * Пакетная вставка точек трека.
     */
    override suspend fun saveTrackPoints(points: List<TrackPoint>) {
        if (points.isEmpty()) return
        dao.insertTrackPoints(points.map { it.toEntity() })
    }

    override fun getWalks(): Flow<List<Walk>> {
        return dao.getAllWalks().map { entities ->
            entities.filter { it.isCompleted == 1 }.map { it.toDomain() }
        }
    }

    override fun getCurrentWalk(): Flow<Walk?> {
        return dao.getCurrentWalk().map { it?.toDomain() }
    }

    override fun getWalkById(id: Long): Flow<Walk?> {
        return dao.getWalkById(id).map { it?.toDomain() }
    }

    // --- Счётчики точек ---

    /**
     * Общее количество точек прогулки.
     */
    fun getTrackPointCount(walkId: Long): Flow<Int> {
        return dao.getTrackPointCount(walkId)
    }

    /**
     * Количество точек, использованных для расчёта дистанции.
     */
    fun getUsedPointCount(walkId: Long): Flow<Int> {
        return dao.getUsedPointCount(walkId)
    }

    /**
     * Количество точек, отфильтрованных из расчёта дистанции.
     */
    fun getFilteredPointCount(walkId: Long): Flow<Int> {
        return dao.getFilteredPointCount(walkId)
    }

    /**
     * Счётчик точек по качеству.
     */
    fun getQualityCounts(walkId: Long): Flow<List<QualityCount>> {
        return dao.getQualityCounts(walkId)
    }

    /**
     * Количество точек с указанной причиной фильтрации.
     */
    fun getPointsByReason(walkId: Long, reason: Int): Flow<Int> {
        return dao.getPointsByReason(walkId, reason)
    }

    /**
     * Считает суммарную дистанцию по точкам с usedForDistance=true.
     * Суммирует haversineDistance между последовательными точками.
     */
    override suspend fun calculateDistanceFromPoints(walkId: Long): Double {
        val points = dao.getTrackPointsForDistance(walkId).first()
        if (points.size < 2) return 0.0

        var total = 0.0
        for (i in 1 until points.size) {
            total += haversineDistance(
                points[i - 1].latitude, points[i - 1].longitude,
                points[i].latitude, points[i].longitude
            )
        }
        return total
    }
}
