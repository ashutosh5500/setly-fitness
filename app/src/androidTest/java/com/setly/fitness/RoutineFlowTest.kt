package com.setly.fitness

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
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
import com.setly.fitness.domain.settings.AppSettings
import com.setly.fitness.feature.log.RestTimerSettings
import com.setly.fitness.feature.log.WorkoutScreen
import com.setly.fitness.feature.log.WorkoutViewModel
import com.setly.fitness.ui.theme.SetlyTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class RoutineFlowTest {
    @get:Rule val compose = createComposeRule()

    @Test fun createsRoutineThenLogsOnePlannedSetWithoutRestTimer() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, WorkoutDatabase::class.java).build()
        try {
            val repository = LocalWorkoutRepository(database.workoutDao())
            runBlocking { repository.initialize() }
            val model = WorkoutViewModel(repository, SavedStateHandle())
            compose.runOnIdle { model.restTimer.configure(RestTimerSettings(seconds = 90, automatic = true), null, false) }
            compose.setContent { SetlyTheme { WorkoutScreen(model, AppSettings(autoSelectNextSet = true)) } }

            compose.onNodeWithText("Use a saved training day").performClick()
            compose.onNodeWithText("New routine").performClick()
            compose.onNodeWithText("Name").performTextInput("Strength")
            compose.onNodeWithText("Save").performClick()
            waitFor("Add day")
            compose.onNodeWithText("Add day").performClick()
            compose.onNodeWithText("Name").performTextInput("Day A")
            compose.onNodeWithText("Save").performClick()
            waitFor("Start Day A")
            compose.onNodeWithText("Add exercise").performClick()
            compose.onNodeWithText("Search exercises").performTextInput("Flat Barbell")
            compose.onNodeWithText("Flat Barbell Bench Press").performClick()
            compose.onNodeWithText("Weight (kg)").performTextInput("50")
            compose.onNodeWithText("Reps").performTextInput("8")
            compose.onNodeWithText("Save targets").performClick()
            waitFor("3 sets · 50 kg × 8")
            compose.onNodeWithText("Start Day A").performClick()
            waitFor("50 kg × 8")
            compose.onAllNodesWithText("50 kg × 8").onFirst().performClick()
            compose.onNodeWithText("Save set").performClick()
            compose.waitUntil(5000) { runBlocking { repository.sets(LocalDate.now()).first().count { it.completed } == 1 } }
            compose.onNodeWithText("Save set").assertIsDisplayed()
            compose.onNodeWithText("Pause").assertDoesNotExist()
            assertEquals(0L, model.restTimer.countdown.value.deadline)

            runBlocking {
                val sets = repository.sets(LocalDate.now()).first()
                assertEquals(3, sets.size)
                assertEquals(1, sets.count { it.completed })
                assertEquals(setOf(50.0), sets.map { it.weightKg }.toSet())
                assertEquals(setOf(8), sets.map { it.reps }.toSet())
            }
        } finally { database.close() }
    }

    @Test fun duplicatesARoutineAndEditsTheCopyNotesFromItsDetailScreen() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, WorkoutDatabase::class.java).build()
        try {
            val repository = LocalWorkoutRepository(database.workoutDao())
            runBlocking {
                repository.saveRoutine("original", "Strength")
                repository.updateRoutineNotes("original", "Original notes")
                repository.saveRoutineDay("original", "day", "Day A")
            }
            val model = WorkoutViewModel(repository, SavedStateHandle())
            compose.setContent { SetlyTheme { WorkoutScreen(model) } }
            compose.onNodeWithContentDescription("Overflow").performClick()
            compose.onNode(hasText("Routines") and hasAnyAncestor(isDialog())).performClick()
            waitFor("Strength")
            compose.onNodeWithText("Strength").performClick()
            compose.onNodeWithContentDescription("Routine options").performClick()
            compose.onNodeWithText("Duplicate routine").performClick()
            compose.onNodeWithText("Save").performClick()
            waitFor("Strength copy")
            compose.onNodeWithText("Original notes").assertIsDisplayed()
            compose.onNodeWithText("Day A").assertIsDisplayed()
            compose.onNodeWithContentDescription("Routine options").performClick()
            compose.onNodeWithText("Edit notes").performClick()
            compose.onNodeWithText("Notes").performTextReplacement("Updated copy notes")
            compose.onNodeWithText("Save").performClick()
            waitFor("Updated copy notes")
            runBlocking {
                val routines = repository.routines().first()
                assertEquals("Original notes", routines.single { it.id == "original" }.notes)
                assertEquals("Updated copy notes", routines.single { it.id != "original" }.notes)
            }
        } finally {
            database.close()
        }
    }

    private fun waitFor(label: String) {
        compose.waitUntil(5000) { compose.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
    }
}
