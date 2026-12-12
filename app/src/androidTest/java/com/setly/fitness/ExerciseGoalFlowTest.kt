package com.setly.fitness

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.setly.fitness.data.LocalWorkoutRepository
import com.setly.fitness.data.WorkoutDatabase
import com.setly.fitness.domain.Exercise
import com.setly.fitness.domain.ExerciseType
import com.setly.fitness.domain.WorkoutSet
import com.setly.fitness.feature.log.WorkoutScreen
import com.setly.fitness.feature.log.WorkoutViewModel
import com.setly.fitness.ui.theme.SetlyTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class ExerciseGoalFlowTest {
    @get:Rule val compose = createComposeRule()

    @Test fun createsGoalFromHomeAndShowsProgressFromWorkoutHistory() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, WorkoutDatabase::class.java).build()
        try {
            val repository = LocalWorkoutRepository(database.workoutDao())
            val exercise = Exercise("first-goal-exercise", "Test Bench Press", "AAA", ExerciseType.WEIGHT_REPS)
            runBlocking {
                repository.initialize()
                repository.saveExercise(exercise)
                repository.saveSet(WorkoutSet("set", exercise.id, LocalDate.now(), weightKg = 50.0, reps = 5))
            }
            val model = WorkoutViewModel(repository, SavedStateHandle())
            compose.setContent { SetlyTheme { WorkoutScreen(model) } }

            compose.onNodeWithContentDescription("Overflow").performClick()
            compose.onNodeWithText("Exercise goals").performClick()
            compose.onNodeWithText("New goal").assertIsEnabled().performClick()
            compose.onNodeWithText("Test Bench Press").assertExists()
            compose.onNodeWithText("Target (kgs)").performTextInput("60")
            compose.onNodeWithText("Save goal").performClick()
            compose.waitUntil(5000) {
                compose.onAllNodesWithText("50 / 60 kgs").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("50 / 60 kgs").assertIsDisplayed()
            val goal = runBlocking { repository.exerciseGoals().first().single() }
            assertEquals(exercise.id, goal.exerciseId)
            assertEquals(60.0, goal.target, 0.0)
        } finally {
            database.close()
        }
    }
}
