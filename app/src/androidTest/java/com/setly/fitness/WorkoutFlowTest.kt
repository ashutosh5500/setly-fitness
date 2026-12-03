package com.setly.fitness

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.setly.fitness.data.LocalWorkoutRepository
import com.setly.fitness.data.WorkoutDatabase
import com.setly.fitness.domain.WorkoutSet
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

class WorkoutFlowTest {
    @get:Rule val compose = createComposeRule()

    @Test fun switchesPersonalRecordTypeAndWorkoutPeriod() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, WorkoutDatabase::class.java).build()
        try {
            val repository = LocalWorkoutRepository(database.workoutDao())
            val date = LocalDate.now()
            val exerciseId = "catalogue-flat-barbell-bench-press"
            runBlocking {
                repository.initialize()
                repository.saveSet(WorkoutSet("past-record", exerciseId, date.minusDays(1), weightKg = 70.0, reps = 1))
                repository.saveSet(WorkoutSet("current-record", exerciseId, date, weightKg = 60.0, reps = 7))
            }
            val model = WorkoutViewModel(repository, SavedStateHandle())
            val settings = mutableStateOf(AppSettings())
            compose.setContent {
                SetlyTheme { WorkoutScreen(model, settings.value, onSettingsChange = { settings.value = it }) }
            }
            compose.waitUntil(5000) {
                compose.onAllNodesWithText("Flat Barbell Bench Press").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Flat Barbell Bench Press").performClick()
            compose.onNodeWithContentDescription("Overflow").performClick()
            compose.onNodeWithText("Personal records").performClick()
            compose.onNodeWithText("1RM · 70 kgs").assertIsDisplayed()
            compose.onNodeWithText("Period: All").performClick()
            compose.onNodeWithText("Workout").performClick()
            compose.onNodeWithText("1RM · 60 kgs").assertIsDisplayed()
            compose.onNodeWithText("Actual records").performClick()
            compose.onNodeWithText("1RM · 72 kgs").assertIsDisplayed()
            compose.onNode(hasText("Best set", substring = true) and hasText(date.toString(), substring = true))
                .assertIsDisplayed()
            compose.onNodeWithText("Estimated 1RM settings").performClick()
            compose.onNodeWithText("Maximum reps").performTextInput("6")
            compose.onNodeWithText("Save limit").performClick()
            compose.onNodeWithText("No records for Flat Barbell Bench Press.").assertIsDisplayed()
            runBlocking {
                val current = repository.sets(date).first().single()
                repository.saveSet(current.copy(reps = 5))
            }
            compose.waitUntil(5000) {
                compose.onAllNodesWithText("1RM · 67.5 kgs").fetchSemanticsNodes().isNotEmpty()
            }
            runBlocking { repository.deleteSet("current-record") }
            compose.waitUntil(5000) {
                compose.onAllNodesWithText("No records for Flat Barbell Bench Press.").fetchSemanticsNodes().isNotEmpty()
            }
        } finally {
            database.close()
        }
    }

    @Test fun copiesAHistoricalSetIntoTodaysWorkout() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, WorkoutDatabase::class.java).build()
        try {
            val repository = LocalWorkoutRepository(database.workoutDao())
            val date = LocalDate.now()
            val exerciseId = "catalogue-flat-barbell-bench-press"
            runBlocking {
                repository.initialize()
                repository.saveSet(WorkoutSet("past", exerciseId, date.minusDays(1), weightKg = 45.0, reps = 6,
                    note = "Historical note"))
                repository.saveSet(WorkoutSet("current", exerciseId, date, weightKg = 50.0, reps = 8))
            }
            val model = WorkoutViewModel(repository, SavedStateHandle())
            compose.setContent { SetlyTheme { WorkoutScreen(model) } }
            compose.waitUntil(5000) {
                compose.onAllNodesWithText("Flat Barbell Bench Press").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Flat Barbell Bench Press").performClick()
            compose.onNodeWithText("History").performClick()
            compose.onNode(hasText("45.0 kgs · 6 reps") and hasAnyAncestor(hasTestTag("exercise-history"))).performClick()
            compose.onNodeWithText("Historical note").assertIsDisplayed()
            compose.onNodeWithText("Copy set to this workout").performClick()
            compose.waitUntil(5000) { runBlocking { repository.sets(date).first().size == 2 } }
            runBlocking {
                val copy = repository.sets(date).first().single { it.id != "current" }
                assertEquals(45.0, copy.weightKg)
                assertEquals(6, copy.reps)
                assertEquals(false, copy.completed)
                assertEquals("", copy.note)
                assertEquals("past", repository.sets(date.minusDays(1)).first().single().id)
            }
        } finally {
            database.close()
        }
    }

    private fun captureLogger(state: String) {
        if (InstrumentationRegistry.getArguments().getString("loggerScreenshots") != "true") return
        compose.waitForIdle()
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val output = automation.executeShellCommand("screencap -p /sdcard/Download/setly-logger-$state.png")
        android.os.ParcelFileDescriptor.AutoCloseInputStream(output).use { it.readBytes() }
    }

    @Test fun selectsExerciseAndSavesThenUpdatesOneSet() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, WorkoutDatabase::class.java).build()
        try {
            val repository = LocalWorkoutRepository(database.workoutDao())
            runBlocking { repository.initialize() }
            val attempts = mutableListOf<String>()
            val failingOnce = object : com.setly.fitness.domain.WorkoutRepository by repository {
                override suspend fun saveSet(set: WorkoutSet, settings: AppSettings) {
                    attempts += set.id
                    if (attempts.size == 1) throw java.io.IOException("Test write failure")
                    repository.saveSet(set, settings)
                }
            }
            val model = WorkoutViewModel(failingOnce, SavedStateHandle())
            compose.setContent { SetlyTheme(darkTheme = true) { WorkoutScreen(model) } }
            compose.onNodeWithText("Add exercise").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("Chest").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Chest").performClick()
            compose.onNodeWithText("Flat Barbell Bench Press").performClick()
            captureLogger("default")
            compose.onNodeWithContentDescription("Weight (kg)").performTextInput("62.5")
            compose.onNodeWithContentDescription("Reps").performTextInput("8")
            compose.onNodeWithText("Log set").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("Retry").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithContentDescription("Weight (kg)").assertTextContains("62.5")
            compose.onNodeWithContentDescription("Reps").assertTextContains("8")
            assertEquals(0L, model.restTimer.countdown.value.deadline)
            captureLogger("error")
            compose.onNodeWithText("Retry").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("62.5 kgs · 8 reps").fetchSemanticsNodes().isNotEmpty() }
            captureLogger("saved")
            compose.onNodeWithText("62.5 kgs · 8 reps").performClick()
            compose.onNodeWithContentDescription("Reps").performTextReplacement("10")
            compose.onNodeWithText("Save changes").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("62.5 kgs · 10 reps").fetchSemanticsNodes().isNotEmpty() }
            runBlocking {
                val sets = repository.sets(LocalDate.now()).first()
                assertEquals(attempts.first(), attempts[1])
                assertEquals(1, sets.size)
                assertEquals(10, sets.single().reps)
            }
            compose.onNodeWithText("History").performClick()
            compose.onNode(hasText("62.5 kgs · 10 reps") and hasAnyAncestor(hasTestTag("exercise-history"))).assertIsDisplayed()
            repeat(3) { compose.onNodeWithContentDescription("Navigate up").performClick() }
            compose.onNodeWithContentDescription("Overflow").performClick()
            compose.onNodeWithTag("training-tools").performScrollToNode(hasText("Workout comment"))
            compose.onNodeWithText("Workout comment").performClick()
            compose.onNodeWithText("Comment").performTextInput("Controlled tempo")
            compose.onNodeWithText("Save comment").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("Controlled tempo").fetchSemanticsNodes().isNotEmpty() }

            compose.onNodeWithContentDescription("Next Day").performClick()
            compose.onNodeWithText("Controlled tempo").assertDoesNotExist()
            compose.onNodeWithText("No sets yet").assertIsDisplayed()
            compose.onNodeWithContentDescription("Previous Day").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("62.5 kgs · 10 reps").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("62.5 kgs · 10 reps").assertIsDisplayed()
            compose.onNodeWithText("Controlled tempo").performClick()
            compose.onNodeWithText("Comment").performTextReplacement("")
            compose.onNodeWithText("Remove comment").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("Controlled tempo").fetchSemanticsNodes().isEmpty() }
            compose.onNodeWithText("62.5 kgs · 10 reps").assertIsDisplayed()
            compose.onNodeWithText("Flat Barbell Bench Press").performClick()
            compose.waitUntil(5000) {
                compose.onAllNodes(hasContentDescription("Reps") and hasText("10")).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithContentDescription("Weight (kg)").assertTextContains("62.5")
            compose.onNodeWithText("Add set").performClick()
            compose.onNodeWithContentDescription("Reps").assertTextEquals("")
        } finally { database.close() }
    }
}
