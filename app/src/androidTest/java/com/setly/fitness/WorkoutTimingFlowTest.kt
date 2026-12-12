package com.setly.fitness

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.setly.fitness.data.LocalWorkoutRepository
import com.setly.fitness.data.WorkoutDatabase
import com.setly.fitness.domain.WorkoutSet
import com.setly.fitness.domain.WorkoutTiming
import com.setly.fitness.domain.settings.AppSettings
import com.setly.fitness.feature.log.WorkoutScreen
import com.setly.fitness.feature.log.WorkoutViewModel
import com.setly.fitness.ui.theme.SetlyTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID

class WorkoutTimingFlowTest {
    @get:Rule val compose = createComposeRule()

    @Test fun manualTimeRequiresAnEndAfterTheStart() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, WorkoutDatabase::class.java).build()
        val repository = LocalWorkoutRepository(database.workoutDao())
        val model = WorkoutViewModel(repository, SavedStateHandle())
        try {
            compose.setContent { SetlyTheme { WorkoutScreen(model) } }
            compose.onNodeWithContentDescription("Overflow").performClick()
            compose.onNodeWithText("Time workout").performClick()
            compose.onNodeWithText("Start time").performTextInput("08:00")
            compose.onNodeWithText("End time").performTextInput("08:00")
            compose.onNodeWithText("End time must be after start time.").assertExists()
            compose.onNodeWithText("Save time").assertIsNotEnabled()
            compose.onNodeWithText("End time").performTextReplacement("08:01")
            compose.onNodeWithText("Save time").assertIsEnabled().performClick()
            compose.waitUntil(5000) {
                compose.onAllNodesWithText("Workout time ·", substring = true).fetchSemanticsNodes().isNotEmpty()
            }
            assertNotNull(runBlocking { repository.workoutTiming(LocalDate.now()).first()?.end })
        } finally {
            runBlocking { model.viewModelScope.coroutineContext[Job]?.cancelAndJoin() }
            database.close()
        }
    }

    @Test fun moveDialogIncludesRecordedTimeAndWarnsBeforeReplacement() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, WorkoutDatabase::class.java).build()
        try {
            val repository = LocalWorkoutRepository(database.workoutDao())
            val today = LocalDate.now()
            val source = today.minusDays(1)
            val start = Instant.parse("${source}T18:00:00Z")
            val end = start.plusSeconds(1800)
            runBlocking {
                repository.initialize()
                val exercise = repository.exercises().first().first()
                repository.saveSet(WorkoutSet("move-set", exercise.id, source, weightKg = 25.0, reps = 8))
                repository.saveWorkoutTiming(WorkoutTiming(source, start, end))
                repository.saveWorkoutTiming(WorkoutTiming(today, start.plusSeconds(60), end.plusSeconds(60)))
            }
            val model = WorkoutViewModel(repository, SavedStateHandle())
            model.setDate(source)
            compose.setContent { SetlyTheme { WorkoutScreen(model) } }
            compose.waitUntil(5000) {
                compose.onAllNodesWithText("25 kg × 8").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithContentDescription("Overflow").performClick()
            compose.onNodeWithText("Move this workout").performClick()
            compose.onNodeWithText("Today").performClick()
            val warning = "This will replace the recorded workout time on $today."
            compose.waitUntil(5000) { compose.onAllNodesWithText(warning).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Move recorded workout time").assertIsDisplayed()
            compose.onNodeWithText(warning).assertIsDisplayed()
            compose.onNodeWithText("Move selected sets").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("1 set moved").fetchSemanticsNodes().isNotEmpty() }
            runBlocking {
                assertEquals(WorkoutTiming(today, start.plus(1, ChronoUnit.DAYS), end.plus(1, ChronoUnit.DAYS)),
                    repository.workoutTiming(today).first())
                assertNull(repository.workoutTiming(source).first())
            }
        } finally {
            database.close()
        }
    }

    @Test fun startsFromHomeAndStopsFromTheElapsedTime() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, WorkoutDatabase::class.java).build()
        try {
            val repository = LocalWorkoutRepository(database.workoutDao())
            val model = WorkoutViewModel(repository, SavedStateHandle())
            compose.setContent { SetlyTheme { WorkoutScreen(model) } }

            compose.onNodeWithContentDescription("Overflow").performClick()
            compose.onNodeWithText("Time workout").performClick()
            compose.onNodeWithText("Start timer").performClick()
            compose.waitUntil(5000) {
                compose.onAllNodesWithText("Workout in progress ·", substring = true).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Workout in progress ·", substring = true).performClick()
            compose.onNodeWithText("Stop timer").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("Save time").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Close").performClick()
            compose.onNodeWithText("Workout time ·", substring = true).assertIsDisplayed()
            val timing = runBlocking { repository.workoutTiming(LocalDate.now()).first() }
            assertNotNull(timing?.end)
        } finally {
            database.close()
        }
    }

    @Test fun startsOnTheFirstCompletionAndStopsOnTheLast() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, WorkoutDatabase::class.java).build()
        try {
            val repository = LocalWorkoutRepository(database.workoutDao())
            repository.initialize()
            val exercise = repository.exercises().first().first()
            val today = LocalDate.now()
            val rules = AppSettings(showCompletedSets = true, workoutTimerAutoStart = true, workoutTimerAutoStop = true)
            val first = WorkoutSet("first", exercise.id, today, completed = false, routinePlanned = true)
            val last = first.copy(id = "last")
            repository.saveSet(first, rules)
            repository.saveSet(last, rules)
            repository.saveSet(first.copy(id = "previous", date = today.minusDays(1), completed = true), rules)
            assertNull(repository.runningWorkoutTiming().first())

            repository.saveSet(first.copy(completed = true), rules)
            val running = checkNotNull(repository.runningWorkoutTiming().first())
            assertEquals(today, running.date)
            assertNull(running.end)
            repository.saveSet(first.copy(completed = true, note = "Updated"), rules)
            assertEquals(running, repository.runningWorkoutTiming().first())

            repository.saveSet(last.copy(completed = true), rules)
            assertNull(repository.runningWorkoutTiming().first())
            val recorded = checkNotNull(repository.workoutTiming(today).first())
            assertEquals(running.start, recorded.start)
            assertNotNull(recorded.end)
            repository.saveSet(first.copy(id = "additional", completed = true), rules)
            assertEquals(recorded, repository.workoutTiming(today).first())
        } finally {
            database.close()
        }
    }

    @Test fun savingOrEditingACompletedSetDoesNotStopARunningTimer() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, WorkoutDatabase::class.java).build()
        try {
            val repository = LocalWorkoutRepository(database.workoutDao())
            repository.initialize()
            val exercise = repository.exercises().first().first()
            val today = LocalDate.now()
            val set = WorkoutSet("logged", exercise.id, today)
            val rules = AppSettings(showCompletedSets = true, workoutTimerAutoStart = true, workoutTimerAutoStop = true)

            repository.saveSet(set, rules)
            val running = checkNotNull(repository.runningWorkoutTiming().first())
            repository.saveSet(set.copy(note = "Edited"), rules)
            assertEquals(running, repository.runningWorkoutTiming().first())
            repository.saveSet(set.copy(completed = false), rules)
            assertEquals(running, repository.runningWorkoutTiming().first())
            repository.saveSet(set.copy(completed = true), rules)
            assertNull(repository.runningWorkoutTiming().first())
            assertNotNull(repository.workoutTiming(today).first()?.end)
        } finally {
            database.close()
        }
    }

    @Test fun copiedSetsOnlyStartTheTimerWithoutCompletionTracking() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, WorkoutDatabase::class.java).build()
        try {
            val repository = LocalWorkoutRepository(database.workoutDao())
            repository.initialize()
            val exercise = repository.exercises().first().first()
            val today = LocalDate.now()
            val yesterday = today.minusDays(1)
            val original = WorkoutSet("original", exercise.id, yesterday)
            val rules = AppSettings(showCompletedSets = true, workoutTimerAutoStart = true)
            repository.saveSet(original)
            repository.copyWorkout(yesterday, today, settings = rules)
            assertNull(repository.runningWorkoutTiming().first())
            val copy = repository.sets(today).first().single()
            repository.deleteSet(copy.id)

            repository.copyWorkout(yesterday, today, settings = rules.copy(showCompletedSets = false))
            assertEquals(today, repository.runningWorkoutTiming().first()?.date)
        } finally {
            database.close()
        }
    }

    @Test fun runningTimerSurvivesReopeningDatabase() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "timing-${UUID.randomUUID()}.db"
        val day = LocalDate.of(2026, 1, 12)
        fun open() = Room.databaseBuilder(context, WorkoutDatabase::class.java, name).build()
        try {
            val first = open()
            val original = try {
                val repository = LocalWorkoutRepository(first.workoutDao())
                repository.startWorkoutTimer(day)
                checkNotNull(repository.workoutTiming(day).first())
            } finally {
                first.close()
            }
            val reopened = open()
            try {
                val repository = LocalWorkoutRepository(reopened.workoutDao())
                assertNull(repository.workoutTiming(day).first()?.end)
                assertEquals(original, repository.workoutTiming(day).first())
                assertTrue(runCatching { repository.startWorkoutTimer(day.plusDays(1)) }.isFailure)
                repository.stopWorkoutTimer(day)
                assertNotNull(repository.workoutTiming(day).first()?.end)
            } finally {
                reopened.close()
            }
        } finally {
            context.deleteDatabase(name)
        }
        Unit
    }
}
