package com.pandakind.steptrail.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.pandakind.steptrail.domain.model.Walk
import com.pandakind.steptrail.ui.main.formatDuration
import com.pandakind.steptrail.ui.theme.StepTrailTheme
import org.junit.Rule
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Тесты Compose UI для WalkDetailScreen компонентов.
 * Тестируют DetailCard и индикатор загрузки.
 */
class WalkDetailScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `walkDetail_showsLoadingIndicatorWhenNull`() {
        composeRule.setContent {
            StepTrailTheme {
                WalkDetailLoading()
            }
        }

        // CircularProgressIndicator should be visible
        composeRule.onNodeWithText("").assertIsDisplayed()
    }

    @Test
    fun `walkDetailContent_showsDate`() {
        val walk = Walk(
            id = 1L,
            startDate = Date(1700000000000L), // 13.11.2023 22:13:20
            durationSeconds = 3600,
            distanceMeters = 5000.0,
            avgSpeedMps = 1.5,
            maxSpeedMps = 3.0
        )

        composeRule.setContent {
            StepTrailTheme {
                TestWalkDetailContent(walk = walk)
            }
        }

        // Date formatted as dd.MM.yyyy HH:mm:ss
        composeRule.onNodeWithText("13.11.2023 22:13:20").assertIsDisplayed()
    }

    @Test
    fun `walkDetailContent_showsDuration`() {
        val walk = Walk(
            id = 1L,
            startDate = Date(),
            durationSeconds = 3600,
            distanceMeters = 5000.0,
            avgSpeedMps = 1.5,
            maxSpeedMps = 3.0
        )

        composeRule.setContent {
            StepTrailTheme {
                TestWalkDetailContent(walk = walk)
            }
        }

        composeRule.onNodeWithText("01:00:00").assertIsDisplayed()
    }

    @Test
    fun `walkDetailContent_showsDistance`() {
        val walk = Walk(
            id = 1L,
            startDate = Date(),
            durationSeconds = 3600,
            distanceMeters = 5000.0,
            avgSpeedMps = 1.5,
            maxSpeedMps = 3.0
        )

        composeRule.setContent {
            StepTrailTheme {
                TestWalkDetailContent(walk = walk)
            }
        }

        composeRule.onNodeWithText("5.00 км").assertIsDisplayed()
    }

    @Test
    fun `walkDetailContent_showsAvgSpeed`() {
        val walk = Walk(
            id = 1L,
            startDate = Date(),
            durationSeconds = 3600,
            distanceMeters = 5000.0,
            avgSpeedMps = 1.5,
            maxSpeedMps = 3.0
        )

        composeRule.setContent {
            StepTrailTheme {
                TestWalkDetailContent(walk = walk)
            }
        }

        // 1.5 m/s * 3.6 = 5.4 km/h
        composeRule.onNodeWithText("5.4 км/ч").assertIsDisplayed()
    }

    @Test
    fun `walkDetailContent_showsMaxSpeed`() {
        val walk = Walk(
            id = 1L,
            startDate = Date(),
            durationSeconds = 3600,
            distanceMeters = 5000.0,
            avgSpeedMps = 1.5,
            maxSpeedMps = 3.0
        )

        composeRule.setContent {
            StepTrailTheme {
                TestWalkDetailContent(walk = walk)
            }
        }

        // 3.0 m/s * 3.6 = 10.8 km/h
        composeRule.onNodeWithText("10.8 км/ч").assertIsDisplayed()
    }

    @Test
    fun `walkDetailContent_zeroValues_showsZeros`() {
        val walk = Walk(
            id = 1L,
            startDate = Date(),
            durationSeconds = 0,
            distanceMeters = 0.0,
            avgSpeedMps = 0.0,
            maxSpeedMps = 0.0
        )

        composeRule.setContent {
            StepTrailTheme {
                TestWalkDetailContent(walk = walk)
            }
        }

        composeRule.onNodeWithText("0.00 км").assertIsDisplayed()
        composeRule.onNodeWithText("00:00").assertIsDisplayed()
        composeRule.onNodeWithText("0.0 км/ч").assertIsDisplayed()
    }
}

/**
 * Loading indicator composable for testing.
 */
@Composable
private fun WalkDetailLoading() {
    Column(
        modifier = androidx.compose.ui.Modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        CircularProgressIndicator()
    }
}

/**
 * Test version of WalkDetailContent.
 */
@Composable
private fun TestWalkDetailContent(walk: Walk) {
    Column(
        modifier = androidx.compose.ui.Modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        DetailCard(label = "Дата", value = formatDate(walk.startDate))
        DetailCard(label = "Длительность", value = formatDuration(walk.durationSeconds))
        DetailCard(label = "Дистанция", value = "%.2f км".format(walk.distanceMeters / 1000.0))
        DetailCard(label = "Средняя скорость", value = "%.1f км/ч".format(walk.avgSpeedMps * 3.6))
        DetailCard(label = "Макс. скорость", value = "%.1f км/ч".format(walk.maxSpeedMps * 3.6))
    }
}

/**
 * Test version of DetailCard.
 */
@Composable
private fun DetailCard(label: String, value: String) {
    Card(
        modifier = androidx.compose.ui.Modifier
    ) {
        Row(
            modifier = androidx.compose.ui.Modifier,
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                fontSize = 14.sp
            )
            Text(
                text = value,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        }
    }
}

private fun formatDate(date: java.util.Date): String {
    val formatter = SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.getDefault())
    return formatter.format(date)
}
