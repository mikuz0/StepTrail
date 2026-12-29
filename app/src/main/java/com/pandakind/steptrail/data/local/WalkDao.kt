package com.pandakind.steptrail.data.local

import androidx.room.*
import com.pandakind.steptrail.data.local.entity.TrackPointEntity
import com.pandakind.steptrail.data.local.entity.WalkEntity
import kotlinx.coroutines.flow.Flow

/**
 * DAO для операций с прогулками и точками трека.
 */
@Dao
interface WalkDao {

    // --- Прогулки ---

    /**
     * Создаёт новую запись о прогулке.
     * ON CONFLICT IGNORE — не перезаписывает существующую прогулку с тем же ID.
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertWalk(walk: WalkEntity): Long

    /**
     * Обновляет существующую запись о прогулке.
     */
    @Update
    suspend fun updateWalk(walk: WalkEntity)

    /**
     * Удаляет запись о прогулке и все связанные точки.
     */
    @Delete
    suspend fun deleteWalk(walk: WalkEntity)

    /**
     * Возвращает Flow списка всех прогулок, отсортированный по дате (новые — первыми).
     */
    @Query("SELECT * FROM walks ORDER BY startDate DESC")
    fun getAllWalks(): Flow<List<WalkEntity>>

    /**
     * Возвращает Flow активной (не завершённой) прогулки.
     */
    @Query("SELECT * FROM walks WHERE isCompleted = 0 LIMIT 1")
    fun getCurrentWalk(): Flow<WalkEntity?>

    /**
     * Возвращает Flow прогулки по ID.
     */
    @Query("SELECT * FROM walks WHERE id = :walkId LIMIT 1")
    fun getWalkById(walkId: Long): Flow<WalkEntity?>

    /**
     * Удаляет самые старые прогулки, оставляя не более maxWalks.
     */
    @Query("DELETE FROM walks WHERE id NOT IN " +
            "(SELECT id FROM walks ORDER BY startDate DESC LIMIT :maxWalks)")
    suspend fun deleteOldestWalks(maxWalks: Int)

    /**
     * Возвращает количество прогулок.
     */
    @Query("SELECT COUNT(*) FROM walks")
    fun getWalkCount(): Flow<Int>

    // --- Точки трека ---

    /**
     * Сохраняет точку трека.
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTrackPoint(trackPoint: TrackPointEntity)

    /**
     * Сохраняет список точек трека (пакетная вставка).
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTrackPoints(points: List<TrackPointEntity>)

    /**
     * Удаляет все точки трека для данной прогулки.
     */
    @Query("DELETE FROM track_points WHERE walkId = :walkId")
    suspend fun deleteTrackPointsForWalk(walkId: Long)

    /**
     * Обновляет максимальную скорость для прогулки.
     */
    @Query("UPDATE walks SET maxSpeedMps = :maxSpeed WHERE id = :walkId")
    suspend fun setMaxSpeed(walkId: Long, maxSpeed: Double)

    // --- Счётчики и аналитика точек ---

    /**
     * Возвращает все точки прогулки, упорядоченные по монотонному времени.
     */
    @Query("SELECT * FROM track_points WHERE walkId = :walkId ORDER BY elapsedRealtimeNanos ASC")
    fun getTrackPointsOrdered(walkId: Long): Flow<List<TrackPointEntity>>

    /**
     * Возвращает точки, используемые для расчёта дистанции, упорядоченные по времени фиксации.
     */
    @Query("SELECT * FROM track_points WHERE walkId = :walkId AND usedForDistance = 1 ORDER BY fixTime ASC")
    fun getTrackPointsForDistance(walkId: Long): Flow<List<TrackPointEntity>>

    /**
     * Общее количество точек прогулки.
     */
    @Query("SELECT COUNT(*) FROM track_points WHERE walkId = :walkId")
    fun getTrackPointCount(walkId: Long): Flow<Int>

    /**
     * Количество точек, использованных для расчёта дистанции.
     */
    @Query("SELECT COUNT(*) FROM track_points WHERE walkId = :walkId AND usedForDistance = 1")
    fun getUsedPointCount(walkId: Long): Flow<Int>

    /**
     * Количество точек, не использованных для расчёта дистанции.
     */
    @Query("SELECT COUNT(*) FROM track_points WHERE walkId = :walkId AND usedForDistance = 0")
    fun getFilteredPointCount(walkId: Long): Flow<Int>

    /**
     * Счётчик точек по каждому качеству.
     * Возвращает пары (quality, count).
     */
    @Query("SELECT quality, COUNT(*) as count FROM track_points WHERE walkId = :walkId GROUP BY quality")
    fun getQualityCounts(walkId: Long): Flow<List<QualityCount>>

    /**
     * Количество точек с указанной причиной (битовая маска).
     */
    @Query("SELECT COUNT(*) FROM track_points WHERE walkId = :walkId AND (reasons & :reason) != 0")
    fun getPointsByReason(walkId: Long, reason: Int): Flow<Int>
}

/**
 * Результат запроса счётчиков по качеству.
 */
data class QualityCount(
    @ColumnInfo(name = "quality")
    val quality: String,
    @ColumnInfo(name = "count")
    val count: Int
)
