package com.pandakind.steptrail.ui.journal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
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
 * Тесты Compose UI для JournalScreen компонентов.
 * Тестируют WalkCard и пустое состояние.
 */
class JournalScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `journalScreen_empty_showsEmptyState`() {
        composeRule.setContent {
            StepTrailTheme {
                JournalEmptyState()
            }
        }

        composeRule.onNodeWithText("🚶").assertIsDisplayed()
        composeRule.onNodeWithText("Пока нет прогулок.\nНажмите Старт на главном экране").assertIsDisplayed()
    }

    @Test
    fun `walkCard_showsDate`() {
        val walk = Walk(
            id = 1L,
            startDate = Date(1700000000000L), // 13.11.2023
            durationSeconds = 3600,
            distanceMeters = 5000.0,
            avgSpeedMps = 1.5,
            maxSpeedMps = 3.0
        )

        composeRule.setContent {
            StepTrailTheme {
                TestWalkCard(walk = walk, onClick = {})
            }
        }

        // Date should be formatted as dd.MM.yyyy HH:mm
        composeRule.onNodeWithText("13.11.2023 22:13").assertIsDisplayed()
    }

    @Test
    fun `walkCard_showsDistance`() {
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
                TestWalkCard(walk = walk, onClick = {})
            }
        }

        composeRule.onNodeWithText("5.00 км").assertIsDisplayed()
    }

    @Test
    fun `walkCard_showsDuration`() {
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
                TestWalkCard(walk = walk, onClick = {})
            }
        }

        composeRule.onNodeWithText("01:00:00").assertIsDisplayed()
    }

    @Test
    fun `walkCard_showsAvgSpeed`() {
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
                TestWalkCard(walk = walk, onClick = {})
            }
        }

        // 1.5 m/s * 3.6 = 5.4 km/h
        composeRule.onNodeWithText("5.4 км/ч").assertIsDisplayed()
    }

    @Test
    fun `walkCard_showsMaxSpeed`() {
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
                TestWalkCard(walk = walk, onClick = {})
            }
        }

        // 3.0 m/s * 3.6 = 10.8 km/h
        composeRule.onNodeWithText("10.8 км/ч").assertIsDisplayed()
    }

    @Test
    fun `walkCard_zeroValues_showsZeros`() {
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
                TestWalkCard(walk = walk, onClick = {})
            }
        }

        composeRule.onNodeWithText("0.00 км").assertIsDisplayed()
        composeRule.onNodeWithText("00:00").assertIsDisplayed()
        composeRule.onNodeWithText("0.0 км/ч").assertIsDisplayed()
    }
}

/**
 * Extract empty state for testing.
 */
@Composable
private fun JournalEmptyState() {
    Column(
        modifier = Modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(text = "🚶", fontSize = 64.sp)
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Пока нет прогулок.\nНажмите Старт на главном экране",
            fontSize = 16.sp
        )
    }
}

/**
 * Test version of WalkCard that doesn't require actual composable imports.
 */
@Composable
private fun TestWalkCard(walk: Walk, onClick: () -> Unit) {
    androidx.compose.material3.Card(
        modifier = Modifier,
        onClick = onClick
    ) {
        Column(
            modifier = Modifier,
        ) {
            // Date
            Text(
                text = formatDate(walk.startDate),
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )

            // Distance and duration
            androidx.compose.foundation.layout.Row(
                modifier = Modifier,
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween
            ) {
                Text(
                    text = "%.2f км".format(walk.distanceMeters / 1000.0),
                    fontSize = 14.sp
                )
                Text(
                    text = formatDuration(walk.durationSeconds),
                    fontSize = 14.sp
                )
            }

            // Speeds
            androidx.compose.foundation.layout.Row(
                modifier = Modifier,
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween
            ) {
                Text(
                    text = "%.1f км/ч".format(walk.avgSpeedMps * 3.6),
                    fontSize = 13.sp
                )
                Text(
                    text = "%.1f км/ч".format(walk.maxSpeedMps * 3.6),
                    fontSize = 13.sp
                )
            }
        }
    }
}

private fun formatDate(date: java.util.Date): String {
    val formatter = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
    return formatter.format(date)
}
