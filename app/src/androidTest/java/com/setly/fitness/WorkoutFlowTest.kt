package com.setly.fitness

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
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

    @Test fun exerciseEditorOffersExistingAndCustomCategories() {
        val chest = com.setly.fitness.domain.Exercise("bench", "Bench", "Chest", com.setly.fitness.domain.ExerciseType.WEIGHT_REPS)
        var savedCategory: String? = null
        compose.setContent {
            SetlyTheme {
                com.setly.fitness.feature.log.ExerciseDialog(
                    exercises = listOf(chest), onDismiss = {}, onSave = { savedCategory = it.category }
                )
            }
        }
        compose.onNodeWithText("Name").performTextInput("New lift")
        compose.onNodeWithText("Category: Select category", substring = true).performClick()
        compose.onNodeWithText("Chest").performClick()
        compose.onNodeWithText("Create").performClick()
        compose.runOnIdle { assertEquals("Chest", savedCategory) }
        compose.onNodeWithText("Category: Chest", substring = true).performClick()
        compose.onNodeWithText("Custom category…").performClick()
        compose.onNodeWithText("Create").assertIsNotEnabled()
        compose.onNodeWithText("Custom category name").performTextInput("Mobility")
        compose.onNodeWithText("Create").performClick()
        compose.runOnIdle { assertEquals("Mobility", savedCategory) }
    }

    @Test fun analysisFiltersAndSortsExercisesByName() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, WorkoutDatabase::class.java).build()
        try {
            val model = WorkoutViewModel(LocalWorkoutRepository(db.workoutDao()), SavedStateHandle())
            val names = listOf("Z press", "alpha press", "Squat")
            val exercises = names.map { com.setly.fitness.domain.Exercise(it, it, "Test", com.setly.fitness.domain.ExerciseType.WEIGHT_REPS) }
            compose.setContent {
                SetlyTheme { com.setly.fitness.feature.log.WorkoutAnalysis(model, exercises, com.setly.fitness.domain.settings.UnitSystem.METRIC, {}, {}) }
            }
            compose.onNodeWithText("Exercise: All exercises").performClick()
            compose.onNodeWithText("Search exercises").performTextInput("PRESS")
            compose.onNodeWithText("Squat").assertDoesNotExist()
            val alpha = compose.onNodeWithText("alpha press").fetchSemanticsNode().boundsInRoot
            val z = compose.onNodeWithText("Z press").fetchSemanticsNode().boundsInRoot
            org.junit.Assert.assertTrue(alpha.top < z.top)
            compose.onNodeWithText("alpha press").performClick()
            compose.onNodeWithText("Exercise: alpha press").assertExists()
        } finally { db.close() }
    }

    @Test fun changingDayWaitsForTheSelectedDaysSets() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, WorkoutDatabase::class.java).build()
        try {
            val repository = LocalWorkoutRepository(db.workoutDao())
            val yesterday = LocalDate.now().minusDays(1)
            val release = kotlinx.coroutines.CompletableDeferred<Unit>()
            val started = kotlinx.coroutines.CompletableDeferred<Unit>()
            val delayed = object : com.setly.fitness.domain.WorkoutRepository by repository {
                override fun sets(date: LocalDate) = kotlinx.coroutines.flow.flow {
                    if (date == yesterday) {
                        started.complete(Unit)
                        release.await()
                    }
                    emit(repository.sets(date).first())
                }
            }
            runBlocking {
                repository.initialize()
                repository.saveSet(WorkoutSet("yesterday", "catalogue-flat-barbell-bench-press", yesterday, weightKg = 62.5, reps = 8))
            }
            val model = WorkoutViewModel(delayed, SavedStateHandle())
            compose.setContent { SetlyTheme { WorkoutScreen(model) } }
            compose.waitUntil(5000) { compose.onAllNodesWithText("No sets yet").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithContentDescription("Previous Day").performClick()
            compose.waitUntil(5000) { started.isCompleted }
            compose.onNodeWithText("No sets yet").assertDoesNotExist()
            compose.onNodeWithText("Today").assertExists()
            compose.onNodeWithContentDescription("Next Day").performClick()
            release.complete(Unit)
            compose.waitUntil(5000) { compose.onAllNodesWithText("No sets yet").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("62.5 kg × 8").assertDoesNotExist()
            compose.onNodeWithContentDescription("Previous Day").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("62.5 kg × 8").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("week streak", substring = true).assertIsDisplayed()
            compose.onRoot().performTouchInput { swipeLeft() }
            compose.waitUntil(5000) { compose.onAllNodesWithText("No sets yet").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("week streak", substring = true).assertIsDisplayed()
            compose.onRoot().performTouchInput { swipeRight() }
            compose.waitUntil(5000) { compose.onAllNodesWithText("62.5 kg × 8").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("week streak", substring = true).assertIsDisplayed()
        } finally { db.close() }
    }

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
            compose.onNodeWithContentDescription("Overflow").performClick()
            compose.onNodeWithText("History").performClick()
            compose.onNode(hasText("45 kg × 6") and hasAnyAncestor(hasTestTag("exercise-history"))).performClick()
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
            compose.onNodeWithText("Save set").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("Retry").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithContentDescription("Weight (kg)").assertTextContains("62.5")
            compose.onNodeWithContentDescription("Reps").assertTextContains("8")
            assertEquals(0L, model.restTimer.countdown.value.deadline)
            captureLogger("error")
            compose.onNodeWithText("Retry").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("62.5 kg × 8").fetchSemanticsNodes().isNotEmpty() }
            captureLogger("saved")
            compose.onNodeWithText("62.5 kg × 8").performClick()
            compose.onNodeWithContentDescription("Reps").performTextReplacement("10")
            compose.onNodeWithText("Save changes").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("62.5 kg × 10").fetchSemanticsNodes().isNotEmpty() }
            runBlocking {
                val sets = repository.sets(LocalDate.now()).first()
                assertEquals(attempts.first(), attempts[1])
                assertEquals(1, sets.size)
                assertEquals(10, sets.single().reps)
            }
            compose.onNodeWithContentDescription("Overflow").performClick()
            compose.onNodeWithText("History").performClick()
            compose.onNode(hasText("62.5 kg × 10") and hasAnyAncestor(hasTestTag("exercise-history"))).assertIsDisplayed()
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
            compose.waitUntil(5000) { compose.onAllNodesWithText("62.5 kg × 10").fetchSemanticsNodes().isNotEmpty() }
            compose.waitUntil(5000) { compose.onNodeWithText("62.5 kg × 10").isDisplayed() }
            compose.onNodeWithText("Controlled tempo").performClick()
            compose.onNodeWithText("Comment").performTextReplacement("")
            compose.onNodeWithText("Remove comment").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("Controlled tempo").fetchSemanticsNodes().isEmpty() }
            compose.waitUntil(5000) { compose.onNodeWithText("62.5 kg × 10").isDisplayed() }
            compose.onNodeWithText("Flat Barbell Bench Press").performClick()
            compose.waitUntil(5000) {
                compose.onAllNodes(hasContentDescription("Reps") and hasText("10")).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithContentDescription("Weight (kg)").assertTextContains("62.5")
            compose.onNodeWithText("Clear").performClick()
            compose.onNodeWithContentDescription("Reps").assertTextEquals("")
        } finally { database.close() }
    }
}
