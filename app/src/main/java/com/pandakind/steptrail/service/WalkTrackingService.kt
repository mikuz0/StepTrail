package com.pandakind.steptrail.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Binder
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.pandakind.steptrail.R
import com.pandakind.steptrail.MainActivity
import com.pandakind.steptrail.data.location.LocationTracker
import com.pandakind.steptrail.domain.repository.WalkRepository
import com.pandakind.steptrail.domain.model.TrackPoint
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/**
 * Foreground Service для трекинга прогулок.
 *
 * КЛЮЧЕВОЕ ИЗМЕНЕНИЕ (v2 fix):
 * - Убран trackingJob?.join() — бесконечный collect вызывал вечный deadlock.
 * - Финализация: cancel() + removeLocationUpdates() + расчёт дистанции из БД.
 * - Уведомление показывает «Поиск сигнала GPS…» при старте.
 */
@AndroidEntryPoint
class WalkTrackingService : Service() {

    private val binder = WalkTrackingBinder()
    private var trackingJob: Job? = null
    private var currentWalkId: Long = 0L
    private var maxSpeedMps: Double = 0.0

    // Статус GPS для уведомления
    private var currentAccuracyMeters: Float? = null
    private var currentGpsStatus: String = ""

    // Зависимости через Hilt — один синглтон для всего приложения
    @Inject
    lateinit var repository: WalkRepository

    @Inject
    lateinit var locationTracker: LocationTracker

    // CoroutineScope для сервиса, отменяемый в onDestroy
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val LOCATION_CHANNEL_ID = "steptrail_location_channel"
    private val NOTIFICATION_ID = 1

    /**
     * Binder для связи сервиса с активностью.
     */
    inner class WalkTrackingBinder : Binder() {
        fun getService(): WalkTrackingService = this@WalkTrackingService
    }

    override fun onCreate() {
        super.onCreate()
        // Hilt уже внедрил зависимости через @Inject
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val walkId = intent.getLongExtra(EXTRA_WALK_ID, 0L)
                currentWalkId = walkId
                maxSpeedMps = 0.0
                currentAccuracyMeters = null
                currentGpsStatus = getString(R.string.gps_searching)
                startTracking()
            }
            ACTION_STOP -> {
                stopTracking()
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    /**
     * Запускает трекинг: foreground notification + GPS updates.
     * Порядок: как в 59766a6 — сначала requestLocationUpdates(), потом collect.
     * replay=1 гарантирует, что точка не потеряется при поздней подписке.
     */
    private fun startTracking() {
        createNotificationChannel()
        val notification = buildNotification()
        startForeground(NOTIFICATION_ID, notification)

        // Сначала запрашиваем обновления — первая точка будет replayed к коллектору
        locationTracker.requestLocationUpdates()

        // Затем подписываемся на поток точек
        trackingJob = serviceScope.launch {
            locationTracker.trackPointFlow.collect { trackPoint ->
                // Обновляем максимальную скорость
                val speedMs = trackPoint.speed.toDouble()
                if (speedMs > maxSpeedMps) {
                    maxSpeedMps = speedMs
                }

                // Обновляем статус GPS для уведомления
                currentAccuracyMeters = trackPoint.accuracy
                currentGpsStatus = when (trackPoint.quality) {
                    com.pandakind.steptrail.domain.model.PointQuality.GOOD -> getString(R.string.gps_active)
                    com.pandakind.steptrail.domain.model.PointQuality.LOW_ACCURACY -> getString(R.string.gps_weak_signal)
                    com.pandakind.steptrail.domain.model.PointQuality.SMALL_STEP -> getString(R.string.gps_active)
                    com.pandakind.steptrail.domain.model.PointQuality.STALE -> getString(R.string.gps_stale, getStaleSeconds(trackPoint))
                    com.pandakind.steptrail.domain.model.PointQuality.DUPLICATE -> getString(R.string.gps_active)
                }

                // Сохраняем ВСЕ точки — сервис не фильтрует
                val tp = trackPoint.copy(walkId = currentWalkId)
                repository.saveTrackPoint(tp)

                // Обновляем уведомление
                updateNotification()
            }
        }
    }

    /**
     * Вычисляет возраст устаревшей точки в секундах.
     */
    private fun getStaleSeconds(trackPoint: TrackPoint): Long {
        return if (trackPoint.fixTime > 0L) {
            (System.currentTimeMillis() - trackPoint.fixTime) / 1000
        } else {
            0L
        }
    }

    /**
     * Останавливает трекинг.
     *
     * Порядок (исправлено — без join() на бесконечном collect):
     * 1. Отменяем коллектор (cancel) — он перестанет принимать новые точки
     * 2. Убираем GPS-обновления
     * 3. Считаем дистанцию из БД по точкам с usedForDistance=true
     * 4. Сохраняем финальные данные
     * 5. Останавливаем сервис
     */
    private fun stopTracking() {
        // 1. Отменяем коллектор (не join — collect бесконечный!)
        trackingJob?.cancel()
        trackingJob = null

        // 2. Убираем GPS-обновления
        locationTracker.removeLocationUpdates()

        // 3. Сохраняем финальные данные (в отдельной корутине, не блокируя stopSelf)
        serviceScope.launch {
            try {
                // Обновляем максимальную скорость
                repository.updateMaxSpeed(currentWalkId, maxSpeedMps)

                // Считаем длительность
                val walk = repository.getWalkById(currentWalkId).first()
                val durationSeconds = if (walk != null) {
                    val startTime = walk.startDate.time
                    val endTime = System.currentTimeMillis()
                    (endTime - startTime) / 1000
                } else {
                    0L
                }

                // Считаем дистанцию из БД по точкам с usedForDistance=true
                val distanceMeters = repository.calculateDistanceFromPoints(currentWalkId)
                val avgSpeedMps = if (durationSeconds > 0) distanceMeters / durationSeconds else 0.0

                // Сохраняем финальные данные
                repository.finishWalk(
                    walkId = currentWalkId,
                    durationSeconds = durationSeconds,
                    distanceMeters = distanceMeters,
                    avgSpeedMps = avgSpeedMps
                )
            } catch (e: Exception) {
                android.util.Log.e("StepTrailService", "Error stopping walk", e)
            }
        }
    }

    /**
     * Создаёт канал уведомлений.
     */
    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            LOCATION_CHANNEL_ID,
            "Геолокация",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Отслеживание прогулок"
        }
        val notificationManager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.createNotificationChannel(channel)
    }

    /**
     * Строит уведомление foreground service.
     * При старте показывает «Поиск сигнала GPS…», затем обновляется.
     */
    private fun buildNotification(): Notification {
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, LOCATION_CHANNEL_ID)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(currentGpsStatus.ifEmpty { getString(R.string.gps_searching) })
            .setSmallIcon(R.drawable.ic_launcher_background)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()
    }

    /**
     * Обновляет содержимое уведомления с текущим GPS-статусом.
     */
    private fun updateNotification() {
        val text = if (currentAccuracyMeters != null) {
            getString(R.string.notification_text_accuracy, currentGpsStatus, currentAccuracyMeters!!.toInt())
        } else {
            currentGpsStatus
        }

        val notification = NotificationCompat.Builder(this, LOCATION_CHANNEL_ID)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_launcher_background)
            .setContentIntent(PendingIntent.getActivity(
                this, 0, Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            ))
            .setOngoing(true)
            .build()

        val notificationManager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(NOTIFICATION_ID, notification)
    }

    companion object {
        const val ACTION_START = "action_start_tracking"
        const val ACTION_STOP = "action_stop_tracking"
        const val EXTRA_WALK_ID = "extra_walk_id"
    }
}
