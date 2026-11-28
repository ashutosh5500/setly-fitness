package com.setly.fitness

import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.setly.fitness.data.LocalWorkoutRepository
import com.setly.fitness.data.WorkoutDatabase
import com.setly.fitness.domain.settings.*
import com.setly.fitness.feature.log.WorkoutScreen
import com.setly.fitness.feature.log.WorkoutViewModel
import com.setly.fitness.feature.settings.WelcomeDialog
import com.setly.fitness.ui.theme.SetlyTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class SettingsFlowTest {
    @get:Rule val compose = createComposeRule()

    @Test fun onboardingRequiresExplicitUnits() {
        var selection: Pair<AppTheme, UnitSystem>? = null
        compose.setContent { SetlyTheme { WelcomeDialog(false) { theme, units -> selection = theme to units } } }
        compose.onNodeWithText("OK").performClick()
        compose.onNodeWithText("Choose a unit system to continue.").assertIsDisplayed()
        compose.runOnIdle { assertEquals(null, selection) }
        compose.onNodeWithText("Imperial (lbs)").performClick()
        compose.onNodeWithText("Dark").performClick()
        compose.onNodeWithText("OK").assertIsEnabled().performClick()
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
            compose.onNodeWithText("Start New Workout").performClick()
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
            compose.onNodeWithText("SAVE").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("100 lbs · 8 reps").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithContentDescription("Complete set: 100 lbs · 8 reps").assertIsDisplayed()
            val before = runBlocking { repository.sets(LocalDate.now()).first().single() }
            assertEquals(45.359237, before.weightKg!!, 0.000000001)
            openSettings()
            compose.runOnIdle { assertFalse(view.keepScreenOn) }
            compose.onNodeWithText("Unit System").performClick()
            compose.onNodeWithText("Metric (kgs)").performClick()
            compose.onNodeWithText("Mark Sets Complete").performClick()
            compose.onNodeWithContentDescription("Navigate up").performClick()
            compose.onNodeWithText("45.359237 kgs · 8 reps").assertIsDisplayed()
            compose.onAllNodes(isToggleable()).assertCountEquals(0)
            val after = runBlocking { repository.sets(LocalDate.now()).first().single() }
            assertEquals(before, after)
        } finally { database.close() }
    }

    private fun openSettings() {
        compose.onNodeWithContentDescription("Overflow").performClick()
        compose.onNodeWithText("Settings").performClick()
    }
}
