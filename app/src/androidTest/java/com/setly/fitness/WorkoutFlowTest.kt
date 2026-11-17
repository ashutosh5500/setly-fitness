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

class WorkoutFlowTest {
    @get:Rule val compose = createComposeRule()

    @Test fun selectsExerciseAndSavesThenUpdatesOneSet() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, WorkoutDatabase::class.java).build()
        try {
            val repository = LocalWorkoutRepository(database.workoutDao())
            runBlocking { repository.initialize() }
            val model = WorkoutViewModel(repository, SavedStateHandle())
            compose.setContent { SetlyTheme { WorkoutScreen(model) } }
            compose.onNodeWithText("Start New Workout").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("Chest").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Chest").performClick()
            compose.onNodeWithText("Bench Press").performClick()
            compose.onNodeWithContentDescription("Weight (kg)").performTextInput("50")
            compose.onNodeWithContentDescription("Reps").performTextInput("8")
            compose.onNodeWithText("SAVE").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("50.0 kgs · 8 reps").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("50.0 kgs · 8 reps").performClick()
            compose.onNodeWithContentDescription("Reps").performTextReplacement("10")
            compose.onNodeWithText("UPDATE").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("50.0 kgs · 10 reps").fetchSemanticsNodes().isNotEmpty() }
            runBlocking {
                val sets = repository.sets(LocalDate.now()).first()
                assertEquals(1, sets.size)
                assertEquals(10, sets.single().reps)
            }
            compose.onNodeWithText("HISTORY").performClick()
            compose.onNode(hasText("50.0 kgs · 10 reps") and hasAnyAncestor(hasTestTag("exercise-history"))).assertIsDisplayed()
            repeat(3) { compose.onNodeWithContentDescription("Navigate up").performClick() }
            compose.onNodeWithContentDescription("Next Day").performClick()
            compose.onNodeWithText("Workout Log Empty").assertIsDisplayed()
            compose.onNodeWithContentDescription("Previous Day").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("50.0 kgs · 10 reps").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("50.0 kgs · 10 reps").assertIsDisplayed()
        } finally { database.close() }
    }
}
