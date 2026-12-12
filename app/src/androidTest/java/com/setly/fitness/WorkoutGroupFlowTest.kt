package com.setly.fitness

import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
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

class WorkoutGroupFlowTest {
    @get:Rule val compose = createComposeRule()

    @Test fun groupsInSelectionOrderAndUngroupsWithoutDeletingSets() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, WorkoutDatabase::class.java).build()
        try {
            val repository = LocalWorkoutRepository(db.workoutDao())
            val day = LocalDate.now()
            runBlocking {
                for ((id, name) in listOf("press" to "Test Press", "row" to "Test Row")) {
                    repository.saveExercise(Exercise(id, name, "Test", ExerciseType.WEIGHT_REPS))
                    repository.saveSet(WorkoutSet("$id-set", id, day, weightKg = 25.0,
                        reps = if (id == "row") 10 else 9, completed = id != "row"))
                }
            }
            val model = WorkoutViewModel(repository, SavedStateHandle())
            compose.runOnIdle { model.restTimer.configure(RestTimerSettings(seconds = 90, automatic = true), null, false) }
            compose.setContent { SetlyTheme { WorkoutScreen(model, AppSettings(showCompletedSets = true)) } }
            compose.waitUntil(5000) { compose.onAllNodesWithContentDescription("Actions for Test Row").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithContentDescription("Actions for Test Row").performClick()
            compose.onNodeWithText("Add to group").performClick()
            compose.onNodeWithText("New group").performClick()
            compose.onNodeWithText("Group name").performTextInput("Superset A")
            compose.onNodeWithText("Group colour: Default").performClick()
            compose.onNodeWithText("Blue").performClick()
            compose.onNode(hasText("Test Press") and hasAnyAncestor(isDialog())).performClick()
            compose.onNodeWithText("Save group").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("Superset A").fetchSemanticsNodes().isNotEmpty() }
            val group = runBlocking { repository.workoutGroups(day).first().single() }
            assertEquals(listOf("row", "press"), group.exerciseIds)
            assertEquals(0xFF3978BB.toInt(), group.colourArgb)
            compose.onNodeWithContentDescription("Complete set: 25 kg × 10").performClick()
            compose.waitUntil(5000) { runBlocking { repository.sets(day).first().all { it.completed } } }
            assertEquals(0L, model.restTimer.countdown.value.deadline)
            compose.onNodeWithText("Test Row").performClick()
            compose.waitUntil(5000) {
                runBlocking { repository.history("row").first().isNotEmpty() } &&
                    compose.onAllNodesWithText("Save set").fetchSemanticsNodes().isNotEmpty()
            }
            compose.waitUntil(5000) {
                compose.onAllNodesWithText("25", substring = false).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Save set").performClick()
            compose.waitUntil(5000) { model.selectedId.value == "press" }
            assertEquals(0L, model.restTimer.countdown.value.deadline)
            compose.waitUntil(5000) {
                compose.onAllNodesWithText("25", substring = false).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Save set").performClick()
            compose.waitUntil(5000) { model.selectedId.value == "row" }
            assertEquals(0L, model.restTimer.countdown.value.deadline)
            compose.onNodeWithContentDescription("Navigate up").performClick()
            compose.onNodeWithText("Superset A").performClick()
            compose.onNodeWithText("Ungroup exercises").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("Superset A").fetchSemanticsNodes().isEmpty() }
            assertEquals(4, runBlocking { repository.sets(day).first().size })
        } finally {
            db.close()
        }
    }
}
