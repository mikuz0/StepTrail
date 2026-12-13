package com.pandakind.steptrail.ui.main

import androidx.lifecycle.ViewModel
import com.pandakind.steptrail.R
import com.pandakind.steptrail.domain.model.Walk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Fake ViewModel для тестирования Compose UI.
 * Позволяет контролировать состояние MainUiState.
 */
class FakeMainViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    fun setState(state: MainUiState) {
        _uiState.value = state
    }

    var toggleTrackingCalled = false
    fun toggleTracking() {
        toggleTrackingCalled = true
    }
}

/**
 * Fake ViewModel для JournalScreen.
 */
class FakeJournalViewModel : ViewModel() {

    private val _walks = MutableStateFlow<List<Walk>>(emptyList())
    val walks: StateFlow<List<Walk>> = _walks.asStateFlow()

    fun setWalks(walks: List<Walk>) {
        _walks.value = walks
    }
}

/**
 * Fake ViewModel для WalkDetailScreen.
 */
class FakeWalkDetailViewModel : ViewModel() {

    private val _walk = MutableStateFlow<Walk?>(null)
    val walk: StateFlow<Walk?> = _walk.asStateFlow()

    fun setWalk(walk: Walk?) {
        _walk.value = walk
    }
}
