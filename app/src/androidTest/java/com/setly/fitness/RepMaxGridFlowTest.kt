package com.setly.fitness

import androidx.compose.ui.test.assertIsDisplayed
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

class RepMaxGridFlowTest {
    @get:Rule val compose = createComposeRule()

    @Test fun comparesBestWeightsAndShowsTheRecordedSetForAnInferredCell() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, WorkoutDatabase::class.java).build()
        try {
            val repository = LocalWorkoutRepository(db.workoutDao())
            val exercise = Exercise("grid-squat", "Comparison squat", "Legs", ExerciseType.WEIGHT_REPS)
            val day = LocalDate.now().minusDays(2)
            runBlocking {
                repository.saveExercise(exercise)
                val five = WorkoutSet("five", exercise.id, day, weightKg = 100.0, reps = 5)
                repository.saveSet(five)
                repository.saveSet(five.copy(id = "tied-later", date = day.plusDays(1)))
                repository.saveSet(five.copy(id = "exact-three", weightKg = 60.0, reps = 3))
                repository.saveSet(five.copy(id = "higher-reps", weightKg = 80.0, reps = 8))
                repository.saveSet(five.copy(id = "planned", weightKg = 200.0, completed = false))
                repository.saveSet(five.copy(id = "deleted", weightKg = 250.0))
                repository.deleteSet("deleted")
                val records = repository.repMaxRecords().first()
                assertEquals(listOf(3, 5, 8), records.map { it.reps })
                assertEquals(listOf(60.0, 100.0, 80.0), records.map { it.weightKg })
                assertEquals(day, records[1].date)
            }
            val model = WorkoutViewModel(repository, SavedStateHandle())
            compose.setContent { SetlyTheme { WorkoutScreen(model) } }
            compose.onNodeWithContentDescription("Overflow").performClick()
            compose.onNodeWithText("Analysis").performClick()
            compose.onNodeWithText("Rep-max grid").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("Rep counts").fetchSemanticsNodes().any { node ->
                androidx.compose.ui.semantics.SemanticsProperties.Disabled !in node.config
            } }
            compose.onNodeWithText("Rep counts").performClick()
            compose.onNodeWithText("Counts separated by commas").performTextInput("3,4,8")
            compose.onNodeWithText("Apply").performClick()
            compose.onNodeWithText("60").assertIsDisplayed()
            compose.onNodeWithText("100").performClick()
            compose.onNodeWithText("100 kgs · 5 reps").assertIsDisplayed()
            compose.onNodeWithText("This 5-rep set fills the 4-rep cell.").assertIsDisplayed()
            compose.onNodeWithText("Close").performClick()
            compose.onNodeWithText("Favourites").performClick()
            compose.onNodeWithText("Save current filters").performClick()
            compose.onNodeWithText("Favourite name").performTextInput("Test comparison")
            compose.onNodeWithText("Save favourite").performClick()
            compose.waitUntil(5000) {
                compose.onAllNodesWithText("Test comparison").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Set as default").performClick()
            compose.waitUntil(5000) {
                compose.onAllNodesWithText("Clear default").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Close").performClick()
            compose.onNodeWithContentDescription("Navigate up").performClick()
            compose.onNodeWithText("Rep-max grid").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("3 reps").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("1 rep").assertDoesNotExist()
            assertEquals(listOf(3, 4, 8), runBlocking { repository.repMaxFavourites().first().single().repCounts })
        } finally {
            db.close()
        }
    }
}
