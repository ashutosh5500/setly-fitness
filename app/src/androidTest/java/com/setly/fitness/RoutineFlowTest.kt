package com.setly.fitness

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.setly.fitness.data.LocalWorkoutRepository
import com.setly.fitness.data.WorkoutDatabase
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

    @Test fun createsRoutineThenLogsOnePlannedSetAndStartsRest() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, WorkoutDatabase::class.java).build()
        try {
            val repository = LocalWorkoutRepository(database.workoutDao())
            runBlocking { repository.initialize() }
            val model = WorkoutViewModel(repository, SavedStateHandle())
            compose.runOnIdle { model.restTimer.configure(90, autoStart = true) }
            compose.setContent { SetlyTheme { WorkoutScreen(model) } }

            compose.onNodeWithContentDescription("Overflow").performClick()
            compose.onNodeWithText("Routines").performClick()
            compose.onNodeWithText("New routine").performClick()
            compose.onNodeWithText("Name").performTextInput("Strength")
            compose.onNodeWithText("Save").performClick()
            waitFor("Add workout day")
            compose.onNodeWithText("Add workout day").performClick()
            compose.onNodeWithText("Name").performTextInput("Day A")
            compose.onNodeWithText("Save").performClick()
            waitFor("Start routine")
            compose.onNodeWithText("Add exercise").performClick()
            compose.onNodeWithText("Search exercises").performTextInput("Flat Barbell")
            compose.onNodeWithText("Flat Barbell Bench Press").performClick()
            compose.onNodeWithText("Weight (kg)").performTextInput("50")
            compose.onNodeWithText("Reps").performTextInput("8")
            compose.onNodeWithText("Save targets").performClick()
            waitFor("3 planned sets")
            compose.onNodeWithText("Start routine").performClick()
            compose.onNodeWithText("Start").performClick()
            waitFor("50.0 kgs · 8 reps")
            compose.onAllNodesWithText("50.0 kgs · 8 reps").onFirst().performClick()
            compose.onNodeWithText("LOG SET").performClick()
            waitFor("Pause")
            compose.onNodeWithText("Pause").performClick()
            compose.onNodeWithText("Resume").assertIsDisplayed()
            compose.onNodeWithText("Stop").performClick()
            compose.onNodeWithText("Resume").assertDoesNotExist()

            runBlocking {
                val sets = repository.sets(LocalDate.now()).first()
                assertEquals(3, sets.size)
                assertEquals(1, sets.count { it.completed })
                assertEquals(setOf(50.0), sets.map { it.weightKg }.toSet())
                assertEquals(setOf(8), sets.map { it.reps }.toSet())
            }
        } finally { database.close() }
    }

    private fun waitFor(label: String) {
        compose.waitUntil(5000) { compose.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
    }
}
