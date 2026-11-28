package com.setly.fitness

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.setly.fitness.data.LocalWorkoutRepository
import com.setly.fitness.data.WorkoutDatabase
import com.setly.fitness.domain.MeasurementType
import com.setly.fitness.feature.log.WorkoutScreen
import com.setly.fitness.feature.log.WorkoutViewModel
import com.setly.fitness.ui.theme.SetlyTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class BodyTrackerFlowTest {
    @get:Rule val compose = createComposeRule()

    @Test fun logsWeightEditsHistoryAndShowsUpdatedChart() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, WorkoutDatabase::class.java).build()
        try {
            val repository = LocalWorkoutRepository(db.workoutDao())
            runBlocking { repository.initialize() }
            val model = WorkoutViewModel(repository, SavedStateHandle())
            compose.setContent { SetlyTheme { WorkoutScreen(model) } }

            compose.onNodeWithContentDescription("Overflow").performClick()
            compose.onNodeWithText("Body Tracker").performClick()
            compose.waitUntil(5000) {
                compose.onAllNodesWithText("Body weight").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Add entry").performClick()
            compose.onNodeWithText("Date (YYYY-MM-DD)").performTextReplacement("2026-01-10")
            compose.onNodeWithText("Value (kgs)").performTextInput("74")
            compose.onNodeWithText("Save entry").performClick()
            compose.waitUntil(5000) {
                compose.onAllNodes(hasText("74 kgs") or hasText("74.0 kgs")).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNode(hasText("74 kgs") or hasText("74.0 kgs")).performClick()
            compose.onNodeWithText("Value (kgs)").performTextReplacement("73.5")
            compose.onNodeWithText("Save entry").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("73.5 kgs").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Set goal").performClick()
            compose.onNodeWithText("Target (kgs)").performTextInput("72")
            compose.onNodeWithText("Save goal").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("1.5 kgs to go").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Chart").performClick()
            compose.onNode(hasText("Goal line: 72 kgs") or hasText("Goal line: 72.0 kgs")).assertIsDisplayed()
            compose.onNodeWithText("Latest: 73.5 kgs").assertIsDisplayed()

            val entry = runBlocking { repository.measurements(MeasurementType.BODY_WEIGHT_ID).first().single() }
            assertEquals(LocalDate.of(2026, 1, 10), entry.date)
            assertEquals(73.5, entry.value, 0.001)

            compose.onNodeWithText("Add entry").performClick()
            compose.onNodeWithText("Date (YYYY-MM-DD)").performTextReplacement("2026-01-10")
            compose.onNodeWithText("Value (kgs)").performTextInput("73")
            val timeField = compose.onNodeWithText("Time (HH:mm, optional)")
            timeField.performTextInput("25:00")
            compose.onNodeWithText("Save entry").assertIsNotEnabled()
            timeField.performTextReplacement("18:30")
            compose.onNodeWithText("Save entry").performClick()
            compose.waitUntil(5000) {
                compose.onAllNodesWithText("Latest: 73 kgs").fetchSemanticsNodes().isNotEmpty()
            }
            val readings = runBlocking { repository.measurements(MeasurementType.BODY_WEIGHT_ID).first() }
            assertEquals(setOf("", "18:30"), readings.map { it.time }.toSet())
            assertEquals(setOf(entry.date), readings.map { it.date }.toSet())
        } finally {
            db.close()
        }
    }
}
