package com.setly.fitness

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.setly.fitness.domain.Exercise
import com.setly.fitness.domain.ExerciseType
import com.setly.fitness.domain.WorkoutSet
import com.setly.fitness.feature.log.HistoryChart
import com.setly.fitness.ui.theme.SetlyTheme
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class ExerciseGraphUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun changesMetricAndValidatesCustomRange() {
        val date = LocalDate.now()
        val exercise = Exercise("bench", "Bench", "Chest", ExerciseType.WEIGHT_REPS)
        val history = listOf(
            WorkoutSet("a", exercise.id, date, weightKg = 50.0, reps = 8),
            WorkoutSet("b", exercise.id, date, weightKg = 60.0, reps = 5))
        compose.setContent {
            SetlyTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) { HistoryChart(exercise, history) }
            }
        }
        compose.waitUntil(5000) {
            compose.onAllNodesWithContentDescription("Max Weight", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Graph: Max Weight", substring = true).performClick()
        compose.onNodeWithText("Workout Volume").performClick()
        compose.waitUntil(5000) {
            compose.onAllNodesWithContentDescription("700.0", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("700.0", substring = true).assertExists()
        compose.onNodeWithText("Date: All", substring = true).performClick()
        compose.onNodeWithText("Custom Date").performClick()
        compose.onNodeWithText("Start date (YYYY-MM-DD)").performTextReplacement(date.toString())
        compose.onNodeWithText("End date (YYYY-MM-DD)").performTextReplacement(date.minusDays(1).toString())
        compose.onNodeWithText("Enter valid dates; start must not be after end.").assertExists()
    }
}
