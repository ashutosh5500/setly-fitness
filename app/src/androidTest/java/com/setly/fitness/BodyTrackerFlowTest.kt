package com.setly.fitness

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.setly.fitness.data.LocalWorkoutRepository
import com.setly.fitness.data.WorkoutDatabase
import com.setly.fitness.domain.MeasurementType
import com.setly.fitness.domain.settings.AppSettings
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

    @Test fun renamesAndDeletesCustomMeasurementWithHistory() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, WorkoutDatabase::class.java).build()
        try {
            val repository = LocalWorkoutRepository(db.workoutDao())
            val type = MeasurementType("waist", "Waist", "cm")
            val entry = com.setly.fitness.domain.MeasurementEntry(type.id, LocalDate.of(2026, 1, 10), 82.0)
            val goal = com.setly.fitness.domain.MeasurementGoal(type.id, 80.0, com.setly.fitness.domain.GoalDirection.AT_MOST)
            runBlocking {
                repository.initialize()
                repository.addMeasurementType(type)
                repository.saveMeasurement(entry, editing = false)
                repository.saveMeasurementGoal(goal)
            }
            val model = WorkoutViewModel(repository, SavedStateHandle())
            val settings = mutableStateOf(AppSettings())
            compose.setContent {
                SetlyTheme { WorkoutScreen(model, settings.value, onSettingsChange = { settings.value = it }) }
            }
            compose.onNodeWithContentDescription("Overflow").performClick()
            compose.onNodeWithText("Body Tracker").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("Body weight").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Body weight").performClick()
            compose.onNodeWithText("Waist").performClick()
            compose.onNodeWithText("Rename measurement").performClick()
            compose.onNodeWithText("Name").performTextReplacement("Waist circumference")
            compose.onNodeWithText("Save").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("Waist circumference").fetchSemanticsNodes().isNotEmpty() }
            runBlocking {
                assertEquals(listOf(entry), repository.measurements(type.id).first())
                assertEquals(goal, repository.measurementGoal(type.id).first())
            }
            compose.onNodeWithText("Manage measurements").performClick()
            compose.onNodeWithContentDescription("Track Waist circumference").performClick().assertIsOff()
            compose.onNodeWithText("Done").performClick()
            compose.onNodeWithText("Body weight").performClick()
            compose.onNodeWithText("Waist circumference").assertDoesNotExist()
            compose.runOnIdle { assertEquals(setOf(type.id), settings.value.hiddenMeasurementIds) }
            compose.onAllNodesWithText("Body weight").onLast().performClick()
            compose.onNodeWithText("Manage measurements").performClick()
            compose.onNodeWithContentDescription("Track Waist circumference").performClick().assertIsOn()
            compose.onNodeWithText("Done").performClick()
            compose.onNodeWithText("Body weight").performClick()
            compose.onNodeWithText("Waist circumference").performClick()
            compose.onNodeWithText("82 cm").assertIsDisplayed()
            compose.onNodeWithText("2 cm to go").assertIsDisplayed()
            compose.onNodeWithText("Change unit").performClick()
            compose.onNodeWithText("New unit").performTextReplacement("mm")
            compose.onNodeWithText("Conversion factor").performTextInput("10")
            compose.onNodeWithText("Save unit").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("820 mm").fetchSemanticsNodes().isNotEmpty() }
            runBlocking {
                assertEquals(entry.copy(value = 820.0), repository.measurements(type.id).first().single())
                assertEquals(goal.copy(target = 800.0), repository.measurementGoal(type.id).first())
                val failed = runCatching {
                    repository.changeMeasurementUnit(type.id, "mm", "overflow", Double.MAX_VALUE)
                }
                org.junit.Assert.assertTrue(failed.isFailure)
                assertEquals("mm", repository.measurementTypes().first().single { it.id == type.id }.unit)
                assertEquals(820.0, repository.measurements(type.id).first().single().value, 0.0)
            }
            compose.onNodeWithText("Delete measurement").performClick()
            compose.onNodeWithText("Delete Waist circumference?").assertIsDisplayed()
            compose.onNodeWithText("Cancel").performClick()
            compose.onNodeWithText("820 mm").assertIsDisplayed()
            compose.onNodeWithText("Delete measurement").performClick()
            compose.onNodeWithText("Delete").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("Body weight").fetchSemanticsNodes().isNotEmpty() }
            runBlocking {
                assertEquals(listOf(MeasurementType.BodyWeight), repository.measurementTypes().first())
                assertEquals(emptyList<com.setly.fitness.domain.MeasurementEntry>(), repository.measurements(type.id).first())
                assertEquals(null, repository.measurementGoal(type.id).first())
            }
            compose.onNodeWithText("Manage measurements").performClick()
            compose.onNodeWithText("Add Body Fat (%)").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("Body Fat").fetchSemanticsNodes().isNotEmpty() }
            assertEquals("%", runBlocking { repository.measurementTypes().first().single { it.name == "Body Fat" }.unit })
        } finally {
            db.close()
        }
    }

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
