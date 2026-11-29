package com.setly.fitness

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.setly.fitness.data.LocalWorkoutRepository
import com.setly.fitness.data.PreparedWorkoutBackup
import com.setly.fitness.data.WorkoutBackup
import com.setly.fitness.data.WorkoutDatabase
import com.setly.fitness.domain.GoalDirection
import com.setly.fitness.domain.ExerciseGoal
import com.setly.fitness.domain.ExerciseGoalMetric
import com.setly.fitness.domain.MeasurementEntry
import com.setly.fitness.domain.MeasurementGoal
import com.setly.fitness.domain.MeasurementType
import com.setly.fitness.domain.WorkoutSet
import com.setly.fitness.domain.RoutineExercise
import com.setly.fitness.domain.RoutineTarget
import com.setly.fitness.domain.RoutineStartMode
import com.setly.fitness.domain.RoutineGroup
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.Instant
import com.setly.fitness.domain.WorkoutTiming
import com.setly.fitness.domain.WorkoutGroup
import com.setly.fitness.domain.RepMaxFavourite
import com.setly.fitness.domain.Exercise
import com.setly.fitness.domain.ExerciseType

class WorkoutBackupTest {
    @Test fun restoresAppPreferencesOnlyWhenRequested() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, WorkoutDatabase::class.java).build()
        try {
            LocalWorkoutRepository(db.workoutDao()).initialize()
            val original = com.setly.fitness.domain.settings.AppSettings(
                theme = com.setly.fitness.domain.settings.AppTheme.DARK, autoSelectNextSet = true,
                trackPersonalRecords = false, estimatedRepLimit = 12,
                hiddenMeasurementIds = setOf("waist", "neck"),
                showHomeCategories = false, showHomeCategoryColors = true, showHomeSetCounts = true,
                skipEmptyWorkoutDays = true, confirmExit = true
            )
            val state = kotlinx.coroutines.flow.MutableStateFlow(original)
            val preferences = object : com.setly.fitness.domain.settings.SettingsRepository {
                override val settings = state
                override suspend fun update(
                    transform: (com.setly.fitness.domain.settings.AppSettings) -> com.setly.fitness.domain.settings.AppSettings
                ) {
                    state.value = transform(state.value)
                }
            }
            val backup = WorkoutBackup(db, preferences)
            val output = ByteArrayOutputStream()
            backup.export { output }
            val snapshot = backup.inspect { output.toByteArray().inputStream() }
            val local = com.setly.fitness.domain.settings.AppSettings(onboardingComplete = true, dismissedGuides = setOf("calendar"))
            state.value = local
            backup.restore(snapshot)
            assertEquals(local, state.value)
            backup.restorePreferences(snapshot)
            assertEquals(original.copy(onboardingComplete = true, dismissedGuides = setOf("calendar")), state.value)
        } finally {
            db.close()
        }
    }

    @Test fun restoresLocalDataAndRollsBackAnInvalidForeignKey() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, WorkoutDatabase::class.java).build()
        try {
            val repository = LocalWorkoutRepository(db.workoutDao())
            val backup = WorkoutBackup(db)
            repository.initialize()
            val day = LocalDate.of(2026, 1, 5)
            val exerciseId = "catalogue-flat-barbell-bench-press"
            val original = WorkoutSet("saved", exerciseId, day, weightKg = 45.0, reps = 6, note = "First set")
            val measurement = MeasurementEntry(MeasurementType.BODY_WEIGHT_ID, day, 75.0)
            val goal = MeasurementGoal(measurement.typeId, 72.0, GoalDirection.AT_MOST)

            repository.saveSet(original)
            val exercise = Exercise("group-exercise", "Accessory lift", "Test", ExerciseType.WEIGHT_REPS)
            repository.saveExercise(exercise)
            repository.saveSet(original.copy(id = "group-set", exerciseId = exercise.id))
            val group = WorkoutGroup("backup-group", day, "Superset A", listOf(exercise.id, exerciseId),
                colourArgb = 0xFF8963C2.toInt())
            repository.saveWorkoutGroup(group)
            val favourite = RepMaxFavourite("backup-favourite", "Strength", listOf(exerciseId), listOf(3, 5), isDefault = true)
            repository.saveRepMaxFavourite(favourite)
            repository.saveWorkoutComment(day, "Session note")
            val timing = WorkoutTiming(day, Instant.parse("2026-01-05T10:00:00Z"), Instant.parse("2026-01-05T11:15:00Z"))
            repository.saveWorkoutTiming(timing)
            repository.saveRoutine("routine", "Strength")
            repository.saveRoutineDay("routine", "routine-day", "Upper")
            val targets = listOf(RoutineTarget(weightKg = 40.0, reps = 8), RoutineTarget(weightKg = 45.0, reps = 6))
            repository.saveRoutineExercise("routine-day", RoutineExercise(
                "routine-exercise", exerciseId, 2, RoutineTarget(), targets, RoutineStartMode.TARGETS
            ))
            repository.saveRoutineExercise("routine-day", RoutineExercise(
                "routine-accessory", exercise.id, 1, RoutineTarget(weightKg = 30.0, reps = 8)
            ))
            val routineGroup = RoutineGroup("routine-group", "Pair", listOf(exercise.id, exerciseId), colourArgb = group.colourArgb)
            repository.saveRoutineGroup("routine-day", routineGroup)
            repository.saveMeasurement(measurement, editing = false)
            repository.saveMeasurementGoal(goal)
            val exerciseGoal = ExerciseGoal(exerciseId, ExerciseGoalMetric.WEIGHT_AND_REPS, 60.0, day,
                day.plusDays(30), minimumReps = 5, title = "Bench target")
            repository.saveExerciseGoal(exerciseGoal)

            val bytes = ByteArrayOutputStream()
            backup.export { bytes }
            val snapshot = backup.inspect { ByteArrayInputStream(bytes.toByteArray()) }

            repository.saveSet(original.copy(id = "later"))
            val invalidRows = snapshot.tableRows.toMutableMap()
            invalidRows["workout_sets"] = invalidRows.getValue("workout_sets").map { row ->
                row.map { if (it == exerciseId) "missing-exercise" else it }
            }
            val failed = runCatching { backup.restore(PreparedWorkoutBackup(snapshot.schemaVersion, invalidRows)) }
            assertTrue(failed.isFailure)
            assertEquals(setOf("saved", "later", "group-set"), repository.sets(day).first().map { it.id }.toSet())

            repository.deleteRoutine("routine")
            repository.deleteWorkoutTiming(day)
            repository.deleteWorkoutGroup(group.id)
            repository.deleteRepMaxFavourite(favourite.id)
            repository.deleteExerciseGoal(exerciseGoal.id)
            assertTrue(repository.exerciseGoals().first().isEmpty())
            repository.deleteMeasurement(measurement.id)
            repository.deleteMeasurementGoal(measurement.typeId)
            backup.restore(snapshot)
            assertEquals(setOf("saved", "group-set"), repository.sets(day).first().map { it.id }.toSet())
            assertEquals(listOf(group), repository.workoutGroups(day).first())
            assertEquals(listOf(favourite), repository.repMaxFavourites().first())
            assertEquals("Session note", repository.workoutComment(day).first())
            assertEquals(timing, repository.workoutTiming(day).first())
            val routine = repository.routines().first().single()
            assertEquals("Strength", routine.name)
            assertEquals(targets, routine.days.single().exercises.first().setTargets)
            assertEquals(listOf(routineGroup), routine.days.single().groups)
            assertEquals(listOf(measurement), repository.measurements(measurement.typeId).first())
            assertEquals(goal, repository.measurementGoal(measurement.typeId).first())
            assertEquals(listOf(exerciseGoal), repository.exerciseGoals().first())

            // Version 7 used [date, typeId, value] for each measurement entry.
            val legacy = JSONObject(bytes.toString(Charsets.UTF_8.name())).put("schema", 7)
            legacy.getJSONObject("tables").apply {
                remove("routine_targets")
                remove("exercise_goals")
                remove("workout_timings")
                remove("workout_group_members")
                remove("workout_groups")
                remove("rep_max_favourites")
                remove("routine_group_members")
                remove("routine_groups")
                remove("routine_set_logs")
                getJSONArray("routines").getJSONArray(0).remove(2)
                getJSONArray("routine_exercises").apply {
                    repeat(length()) { getJSONArray(it).remove(8) }
                }
                put("measurement_entries", JSONArray().put(
                    JSONArray().put(day.toString()).put(measurement.typeId).put(measurement.value)
                ))
            }
            val legacySnapshot = backup.inspect { legacy.toString().byteInputStream() }
            repository.deleteMeasurement(measurement.id)
            backup.restore(legacySnapshot)
            assertEquals(listOf(measurement), repository.measurements(measurement.typeId).first())
        } finally {
            db.close()
        }
    }
}
