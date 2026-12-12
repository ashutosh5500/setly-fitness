package com.setly.fitness

import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.setly.fitness.data.LocalWorkoutRepository
import com.setly.fitness.data.WorkoutDatabase
import com.setly.fitness.domain.settings.AppSettings
import com.setly.fitness.domain.settings.AppTheme
import com.setly.fitness.domain.settings.UnitSystem
import com.setly.fitness.feature.log.WorkoutScreen
import com.setly.fitness.feature.log.WorkoutViewModel
import com.setly.fitness.feature.settings.WelcomeScreen
import com.setly.fitness.ui.theme.SetlyTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class SettingsFlowTest {
    @get:Rule val compose = createComposeRule()

    @Test fun onboardingRequiresExplicitUnits() {
        var selection: Pair<AppTheme, UnitSystem>? = null
        compose.setContent { SetlyTheme { WelcomeScreen(false) { theme, units -> selection = theme to units } } }
        compose.onNodeWithText("Continue").performClick()
        compose.onNodeWithText("Choose a unit system to continue.").assertIsDisplayed()
        compose.runOnIdle { assertEquals(null, selection) }
        compose.onNodeWithText("Pounds and miles").performClick()
        compose.onNodeWithText("Choose a unit system to continue.").assertDoesNotExist()
        compose.onNodeWithText("Dark").performScrollTo().performClick()
        compose.onNodeWithText("Continue in imperial").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(AppTheme.DARK to UnitSystem.IMPERIAL, selection) }
    }

    @Test fun changingUnitsPreservesBaseValuesAndSettingsControlTracker() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, WorkoutDatabase::class.java).build()
        try {
            val repository = LocalWorkoutRepository(database.workoutDao())
            runBlocking { repository.initialize() }
            val model = WorkoutViewModel(repository, SavedStateHandle())
            var settings by mutableStateOf(AppSettings(onboardingComplete = true))
            lateinit var view: View
            compose.setContent {
                view = LocalView.current
                SetlyTheme(settings.theme == AppTheme.DARK) {
                    WorkoutScreen(model, settings, false, { settings = it })
                }
            }
            compose.onNodeWithText("Add exercise").performClick()
            compose.onNodeWithText("Got it").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("Chest").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Chest").performClick()
            compose.onNodeWithText("Flat Barbell Bench Press").performClick()
            openSettings()
            compose.onNodeWithText("Unit System").performClick()
            compose.onNodeWithText("Imperial (lbs)").performClick()
            compose.onNodeWithText("Mark Sets Complete").performClick()
            compose.onNodeWithText("Keep Screen On").performScrollTo().performClick()
            compose.runOnIdle { assertFalse(view.keepScreenOn) }
            compose.onNodeWithContentDescription("Navigate up").performClick()
            compose.runOnIdle { assertTrue(view.keepScreenOn) }
            compose.onNodeWithContentDescription("Weight (lbs)").performTextInput("100")
            compose.onNodeWithContentDescription("Reps").performTextInput("8")
            compose.onNodeWithText("Save set").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("100 lbs × 8").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithContentDescription("Complete set: 100 lbs × 8").assertIsDisplayed()
            val before = runBlocking { repository.sets(LocalDate.now()).first().single() }
            assertEquals(45.359237, before.weightKg!!, 0.000000001)
            openSettings()
            compose.runOnIdle { assertFalse(view.keepScreenOn) }
            compose.onNodeWithText("Unit System").performClick()
            compose.onNodeWithText("Metric (kgs)").performClick()
            compose.onNodeWithText("Mark Sets Complete").performClick()
            compose.onNodeWithContentDescription("Navigate up").performClick()
            compose.onNodeWithText("45.359237 kg × 8").assertIsDisplayed()
            compose.onAllNodes(isToggleable()).assertCountEquals(0)
            val after = runBlocking { repository.sets(LocalDate.now()).first().single() }
            assertEquals(before, after)
        } finally { database.close() }
    }

    @Test fun replaysGuidesAndDeletesOnlyWorkoutHistoryAfterConfirmation() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, WorkoutDatabase::class.java).build()
        try {
            val repository = LocalWorkoutRepository(database.workoutDao())
            val today = LocalDate.now()
            val exerciseId = "catalogue-flat-barbell-bench-press"
            val set = com.setly.fitness.domain.WorkoutSet("test", exerciseId, today, weightKg = 50.0, reps = 5)
            val reading = com.setly.fitness.domain.MeasurementEntry("body-weight", today, 70.0)
            runBlocking {
                repository.initialize()
                repository.saveSet(set)
                repository.saveSet(set.copy(id = "older", date = today.minusDays(3)))
                repository.saveWorkoutComment(today, "Workout history")
                repository.startWorkoutTimer(today)
                repository.saveMeasurement(reading, editing = false)
            }
            val model = WorkoutViewModel(repository, SavedStateHandle())
            var settings by mutableStateOf(AppSettings(onboardingComplete = true, dismissedGuides = setOf("home")))
            var exits = 0
            compose.setContent {
                SetlyTheme {
                    WorkoutScreen(model, settings, onSettingsChange = { settings = it }, onExit = { exits++ })
                }
            }
            openSettings()
            compose.onNodeWithText("Workout log display").performScrollTo().performClick()
            compose.onNodeWithText("Category names").performClick()
            compose.onNodeWithText("Set counts").performClick()
            compose.onNodeWithText("Done").performClick()
            compose.onNodeWithText("Workout log navigation").performScrollTo().performClick()
            compose.onNodeWithText("Skip empty days").performClick()
            compose.onNodeWithText("Confirm before exiting").performClick()
            compose.onNodeWithText("Done").performClick()
            compose.onNodeWithContentDescription("Navigate up").performClick()
            compose.onNodeWithText("1 set").assertIsDisplayed()
            compose.onNodeWithText("Chest").assertDoesNotExist()
            compose.onNodeWithContentDescription("Previous Day").performClick()
            compose.waitUntil(5000) { model.date.value == today.minusDays(3).toString() }
            compose.onNodeWithContentDescription("Next Day").performClick()
            compose.waitUntil(5000) { model.date.value == today.toString() }

            val instrumentation = InstrumentationRegistry.getInstrumentation()
            instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
            compose.onNodeWithText("Exit Setly?").assertIsDisplayed()
            compose.onNodeWithText("Cancel").performClick()
            compose.runOnIdle { assertEquals(0, exits) }
            instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
            compose.onNodeWithText("Exit").performClick()
            compose.runOnIdle { assertEquals(1, exits) }

            openSettings()
            compose.onNodeWithText("Replay guides").performScrollTo().performClick()
            compose.onNodeWithText("Replay").performClick()
            compose.runOnIdle { assertTrue(settings.dismissedGuides.isEmpty()) }

            compose.onNodeWithText("Delete workout history").performScrollTo().performClick()
            compose.onNodeWithText("Cancel").performClick()
            assertEquals(listOf(set), runBlocking { repository.sets(today).first() })
            compose.onNodeWithText("Delete workout history").performScrollTo().performClick()
            compose.onNodeWithText("Delete history").performClick()
            compose.waitUntil(5000) { runBlocking { repository.sets(today).first().isEmpty() } }
            runBlocking {
                assertTrue(repository.sets(today.minusDays(3)).first().isEmpty())
                assertEquals("", repository.workoutComment(today).first())
                assertNull(repository.workoutTiming(today).first())
                assertEquals(listOf(reading), repository.measurements("body-weight").first())
                assertTrue(repository.exercises().first().any { it.id == exerciseId })
            }
        } finally {
            database.close()
        }
    }

    private fun openSettings() {
        compose.onNodeWithContentDescription("Overflow").performClick()
        compose.onNodeWithText("Settings").performClick()
    }
}
