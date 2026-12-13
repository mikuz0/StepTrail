package com.pandakind.steptrail.ui.main

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.pandakind.steptrail.ui.theme.StepTrailTheme
import org.junit.Rule
import org.junit.Test

/**
 * Тесты Compose UI для MainScreen компонентов.
 * Тестируют отдельные composables (GpsStatusIndicator, TrackingButton, StatisticsGrid).
 */
class MainScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `gpsStatusIndicator_noPermission_showsText`() {
        composeRule.setContent {
            StepTrailTheme {
                GpsStatusIndicator(status = GpsStatus.NO_PERMISSION)
            }
        }
        composeRule.onNodeWithText("Нет разрешения на геолокацию").assertIsDisplayed()
    }

    @Test
    fun `gpsStatusIndicator_searching_showsText`() {
        composeRule.setContent {
            StepTrailTheme {
                GpsStatusIndicator(status = GpsStatus.SEARCHING)
            }
        }
        composeRule.onNodeWithText("Поиск сигнала GPS…").assertIsDisplayed()
    }

    @Test
    fun `gpsStatusIndicator_active_showsText`() {
        composeRule.setContent {
            StepTrailTheme {
                GpsStatusIndicator(status = GpsStatus.ACTIVE)
            }
        }
        composeRule.onNodeWithText("GPS активен").assertIsDisplayed()
    }

    @Test
    fun `trackingButton_notTracking_showsStartText`() {
        composeRule.setContent {
            StepTrailTheme {
                TrackingButton(isTracking = false, onClick = {})
            }
        }
        composeRule.onNodeWithText("Старт").assertIsDisplayed()
    }

    @Test
    fun `trackingButton_tracking_showsStopText`() {
        composeRule.setContent {
            StepTrailTheme {
                TrackingButton(isTracking = true, onClick = {})
            }
        }
        composeRule.onNodeWithText("Стоп").assertIsDisplayed()
    }

    @Test
    fun `statisticsGrid_showsAllStatRows`() {
        val uiState = MainUiState(
            isTracking = true,
            currentSpeedKmh = 12.5,
            avgSpeedKmh = 8.0,
            distanceKm = 1.23,
            durationSeconds = 3661
        )

        composeRule.setContent {
            StepTrailTheme {
                Column {
                    StatisticsGrid(uiState = uiState)
                }
            }
        }

        // Verify all stat labels are displayed
        composeRule.onNodeWithText("Скорость").assertIsDisplayed()
        composeRule.onNodeWithText("Средняя скорость").assertIsDisplayed()
        composeRule.onNodeWithText("Дистанция").assertIsDisplayed()
        composeRule.onNodeWithText("Длительность").assertIsDisplayed()
    }

    @Test
    fun `statisticsGrid_showsCurrentSpeedValue`() {
        val uiState = MainUiState(currentSpeedKmh = 18.0)

        composeRule.setContent {
            StepTrailTheme {
                Column {
                    StatisticsGrid(uiState = uiState)
                }
            }
        }

        composeRule.onNodeWithText("18.0 км/ч").assertIsDisplayed()
    }

    @Test
    fun `statisticsGrid_showsDistanceValue`() {
        val uiState = MainUiState(distanceKm = 2.50)

        composeRule.setContent {
            StepTrailTheme {
                Column {
                    StatisticsGrid(uiState = uiState)
                }
            }
        }

        composeRule.onNodeWithText("2.50 км").assertIsDisplayed()
    }

    @Test
    fun `statisticsGrid_showsDurationValue`() {
        val uiState = MainUiState(durationSeconds = 3661)

        composeRule.setContent {
            StepTrailTheme {
                Column {
                    StatisticsGrid(uiState = uiState)
                }
            }
        }

        composeRule.onNodeWithText("01:01:01").assertIsDisplayed()
    }

    @Test
    fun `statisticsGrid_showsAverageSpeedValue`() {
        val uiState = MainUiState(avgSpeedKmh = 10.5)

        composeRule.setContent {
            StepTrailTheme {
                Column {
                    StatisticsGrid(uiState = uiState)
                }
            }
        }

        composeRule.onNodeWithText("10.5 км/ч").assertIsDisplayed()
    }

    @Test
    fun `statisticsGrid_zeroValues_showsZeros`() {
        val uiState = MainUiState(
            currentSpeedKmh = 0.0,
            avgSpeedKmh = 0.0,
            distanceKm = 0.0,
            durationSeconds = 0
        )

        composeRule.setContent {
            StepTrailTheme {
                Column {
                    StatisticsGrid(uiState = uiState)
                }
            }
        }

        composeRule.onNodeWithText("0.0 км/ч").assertIsDisplayed()
        composeRule.onNodeWithText("0.00 км").assertIsDisplayed()
        composeRule.onNodeWithText("00:00").assertIsDisplayed()
    }
}
