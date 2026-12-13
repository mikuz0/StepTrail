package com.pandakind.steptrail.ui.main

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pandakind.steptrail.data.location.LocationTracker
import com.pandakind.steptrail.domain.repository.WalkRepository
import com.pandakind.steptrail.domain.usecase.StartWalkUseCase
import com.pandakind.steptrail.service.WalkTrackingService
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * ViewModel главного экрана.
 * Управляет сервисом трекинга и таймером.
 * Бизнес-логика вынесена в TrackingController.
 */
@HiltViewModel
class MainViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    startWalkUseCase: StartWalkUseCase,
    repository: WalkRepository,
    private val locationTracker: LocationTracker
) : ViewModel() {

    private val trackingController = TrackingController(startWalkUseCase, repository)
    val uiState = trackingController.uiState

    private var locationJob: Job? = null
    private var timerJob: Job? = null

    private companion object {
        const val TAG = "StepTrailVM"
    }

    /**
     * Запускает или останавливает прогулку.
     */
    fun toggleTracking() {
        viewModelScope.launch {
            trackingController.toggleTracking()
            if (uiState.value.isTracking) {
                startTrackingService()
                startTimer()
                subscribeToLocationUpdates()
            } else {
                stopTrackingService()
                timerJob?.cancel()
                timerJob = null
                locationJob?.cancel()
                locationJob = null
                locationTracker.removeLocationUpdates()
            }
        }
    }

    /**
     * Запускает таймер обновления durationSeconds.
     */
    private fun startTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                if (!uiState.value.isTracking) break
                val elapsed = (System.currentTimeMillis() - trackingController.startTimeMillis) / 1000
                trackingController.updateDuration(elapsed)
                delay(1000)
            }
        }
    }

    /**
     * Подписывается на обновления геолокации и обновляет UI.
     */
    private fun subscribeToLocationUpdates() {
        locationJob?.cancel()
        locationJob = viewModelScope.launch {
            Log.d(TAG, "Subscribed to locationFlow")
            locationTracker.locationFlow.collect { location ->
                Log.d(TAG, "VM got location: lat=${location.latitude}, speed=${location.speed}")

                val locationData = TrackingController.LocationData(
                    latitude = location.latitude,
                    longitude = location.longitude,
                    accuracy = location.accuracy,
                    speed = location.speed
                )
                trackingController.processLocationUpdate(locationData)
            }
        }
    }

    /**
     * Запускает WalkTrackingService.
     */
    private fun startTrackingService() {
        val intent = Intent(context, WalkTrackingService::class.java).apply {
            action = WalkTrackingService.ACTION_START
            putExtra(WalkTrackingService.EXTRA_WALK_ID, uiState.value.walkId)
        }
        ContextCompat.startForegroundService(context, intent)
    }

    /**
     * Останавливает WalkTrackingService.
     */
    private fun stopTrackingService() {
        val intent = Intent(context, WalkTrackingService::class.java).apply {
            action = WalkTrackingService.ACTION_STOP
        }
        context.startService(intent)
    }
}
