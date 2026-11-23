package com.setly.fitness

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.setly.fitness.data.LocalWorkoutRepository
import com.setly.fitness.data.WorkoutDatabase
import com.setly.fitness.data.FitNotesImport
import com.setly.fitness.data.readFitNotesExport
import com.setly.fitness.data.readFitNotesFile
import com.setly.fitness.data.readFitNotesCsv
import com.setly.fitness.domain.MeasurementType
import com.setly.fitness.domain.GoalDirection
import com.setly.fitness.domain.RoutineStartMode
import com.setly.fitness.domain.MeasurementGoal
import com.setly.fitness.domain.FitNotesImportResult
import com.setly.fitness.domain.WorkoutSet
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.DayOfWeek
import com.setly.fitness.domain.settings.AppSettings
import com.setly.fitness.domain.settings.AppTheme
import com.setly.fitness.domain.settings.UnitSystem

class FitNotesImportTest {
    @Test fun importsFitNotesBackupHistoryWithoutReplacingLocalData() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File.createTempFile("fitnotes-test-", ".fitnotes", context.cacheDir)
        val date = LocalDate.of(2026, 1, 5)
        try {
            SQLiteDatabase.openOrCreateDatabase(file, null).use { source ->
                val statements = listOf(
                    "CREATE TABLE Category (_id INTEGER PRIMARY KEY, name TEXT)",
                    "CREATE TABLE exercise (_id INTEGER PRIMARY KEY, name TEXT, category_id INTEGER, exercise_type_id INTEGER)",
                    "CREATE TABLE training_log (_id INTEGER PRIMARY KEY, exercise_id INTEGER, date DATE, metric_weight INTEGER, reps INTEGER, distance INTEGER, unit INTEGER, duration_seconds INTEGER, is_pending_update INTEGER)",
                    "CREATE TABLE Comment (_id INTEGER PRIMARY KEY, owner_id INTEGER, owner_type_id INTEGER, comment TEXT)",
                    "CREATE TABLE MeasurementUnit (_id INTEGER PRIMARY KEY, short_name TEXT)",
                    "CREATE TABLE Measurement (_id INTEGER PRIMARY KEY, name TEXT, unit_id INTEGER, goal_type INTEGER, goal_value REAL)",
                    "CREATE TABLE WorkoutComment (_id INTEGER PRIMARY KEY, date TEXT, comment TEXT)",
                    "CREATE TABLE settings (_id INTEGER PRIMARY KEY, metric INTEGER, first_day_of_week INTEGER, app_theme_id INTEGER, mark_sets_complete INTEGER, keep_screen_on INTEGER)",
                    "INSERT INTO settings VALUES (1, 0, 2, 1, 1, 1)",
                    "CREATE TABLE Routine (_id INTEGER PRIMARY KEY, name TEXT, notes TEXT)",
                    "CREATE TABLE RoutineSection (_id INTEGER PRIMARY KEY, routine_id INTEGER, name TEXT, sort_order INTEGER)",
                    "CREATE TABLE RoutineSectionExercise (_id INTEGER PRIMARY KEY, routine_section_id INTEGER, exercise_id INTEGER, sort_order INTEGER, populate_sets_type INTEGER)",
                    "CREATE TABLE RoutineSectionExerciseSet (_id INTEGER PRIMARY KEY, routine_section_exercise_id INTEGER, metric_weight INTEGER, reps INTEGER, sort_order INTEGER, distance INTEGER, duration_seconds INTEGER, unit INTEGER)",
                    "CREATE TABLE MeasurementRecord (_id INTEGER PRIMARY KEY, measurement_id INTEGER, date TEXT, time TEXT, value REAL, comment TEXT)",
                    "INSERT INTO Category VALUES (1, 'Cardio')",
                    "INSERT INTO exercise VALUES (1, 'Running (Outdoor)', 1, 1)",
                    "INSERT INTO Routine VALUES (1, 'Run days', 'Build pace gradually')",
                    "INSERT INTO RoutineSection VALUES (1, 1, 'Intervals', 1)",
                    "INSERT INTO RoutineSection VALUES (2, 1, 'Previous run', 0)",
                    "INSERT INTO RoutineSectionExercise VALUES (1, 1, 1, 0, 1)",
                    "INSERT INTO RoutineSectionExercise VALUES (2, 2, 1, 0, 2)",
                    "INSERT INTO RoutineSectionExerciseSet VALUES (1, 1, 0, 0, 1, 800, 240, 2)",
                    "INSERT INTO RoutineSectionExerciseSet VALUES (2, 1, 0, 0, 0, 400, 110, 2)",
                    "INSERT INTO training_log VALUES (1, 1, '$date', 0, 0, 2.5, 5, 1200, 0)",
                    "INSERT INTO training_log VALUES (2, 1, '$date', 0, 0, 800, 2, 0, 1)",
                    "INSERT INTO Comment VALUES (1, 1, 1, 'Trail')",
                    "INSERT INTO MeasurementUnit VALUES (3, 'lbs')",
                    "INSERT INTO MeasurementUnit VALUES (4, 'cm')",
                    "INSERT INTO Measurement VALUES (1, 'Bodyweight', 3, 3, 160)",
                    "INSERT INTO Measurement VALUES (2, 'Waist', 4, 3, 84.5)",
                    "INSERT INTO WorkoutComment VALUES (1, '$date', 'From FitNotes')",
                    "INSERT INTO WorkoutComment VALUES (2, '${date.minusDays(1)}', 'Recovery day')",
                    "INSERT INTO MeasurementRecord VALUES (1, 1, '$date', '08:00:00', 165, 'Morning')"
                )
                statements.forEach { source.execSQL(it) }
            }
            val preview = file.inputStream().use { readFitNotesFile(it, context.cacheDir) } as FitNotesImport.Backup
            val localPreferences = AppSettings(onboardingComplete = true, dismissedGuides = setOf("home"))
            val preferences = checkNotNull(preview.preferences).applyTo(localPreferences)
            assertEquals(localPreferences.copy(
                theme = AppTheme.DARK, unitSystem = UnitSystem.IMPERIAL, firstDayOfWeek = DayOfWeek.MONDAY,
                showCompletedSets = true, keepScreenOn = true
            ), preferences)
            val database = Room.inMemoryDatabaseBuilder(context, WorkoutDatabase::class.java).build()
            try {
                val repository = LocalWorkoutRepository(database.workoutDao())
                repository.initialize()
                val local = WorkoutSet("local", "deadlift", date, weightKg = 80.0, reps = 5)
                repository.saveSet(local)
                repository.saveWorkoutComment(date, "Local workout comment")
                val localGoal = MeasurementGoal(MeasurementType.BODY_WEIGHT_ID, 71.0, GoalDirection.AT_MOST)
                repository.saveMeasurementGoal(localGoal)
                assertEquals(FitNotesImportResult(6, 2), repository.importFitNotesBackup(preview.data))
                assertEquals(FitNotesImportResult(0, 8), repository.importFitNotesBackup(preview.data))
                assertEquals("Local workout comment", repository.workoutComment(date).first())
                assertEquals("Recovery day", repository.workoutComment(date.minusDays(1)).first())
                assertEquals(localGoal, repository.measurementGoal(MeasurementType.BODY_WEIGHT_ID).first())
                val waist = repository.measurementTypes().first().single { it.name == "Waist" }
                val exactGoal = repository.measurementGoal(waist.id).first()!!
                assertEquals(MeasurementGoal(waist.id, 84.5, GoalDirection.EXACT), exactGoal)
                assertEquals(1.0, exactGoal.remaining(83.5), 0.0)
                assertEquals(1.0, exactGoal.remaining(85.5), 0.0)
                val sets = repository.sets(date).first()
                assertTrue(local in sets)
                val logged = sets.single { it.note == "Trail" }
                assertEquals(4.02336, logged.distanceKm!!, 0.00001)
                assertEquals(1200, logged.durationSeconds)
                assertTrue(logged.completed)
                val planned = sets.single { it.routinePlanned }
                assertEquals(0.8, planned.distanceKm!!, 0.00001)
                assertEquals(false, planned.completed)
                val reading = repository.measurements(MeasurementType.BODY_WEIGHT_ID).first().single()
                assertEquals(74.84274105, reading.value, 0.00001)
                assertEquals("Morning", reading.comment)

                repository.deleteMeasurementGoal(MeasurementType.BODY_WEIGHT_ID)
                assertEquals(FitNotesImportResult(1, 7), repository.importFitNotesBackup(preview.data))
                val importedGoal = repository.measurementGoal(MeasurementType.BODY_WEIGHT_ID).first()!!
                assertEquals(GoalDirection.EXACT, importedGoal.direction)
                assertEquals(72.5747792, importedGoal.target, 0.00001)

                val routine = repository.routines().first().single()
                assertEquals("Build pace gradually", routine.notes)
                assertEquals(listOf("Previous run", "Intervals"), routine.days.map { it.name })
                val previousDate = date.plusDays(2)
                repository.startRoutineDay(routine.days.first().id, previousDate, RoutineStartMode.TEMPLATE)
                assertEquals(listOf(1200), repository.sets(previousDate).first().map { it.durationSeconds })
                val intervalDate = date.plusDays(3)
                repository.startRoutineDay(routine.days.last().id, intervalDate, RoutineStartMode.TEMPLATE)
                assertEquals(listOf(0.4, 0.8), repository.sets(intervalDate).first().map { it.distanceKm })
                assertEquals(listOf(110, 240), repository.sets(intervalDate).first().map { it.durationSeconds })
            } finally {
                database.close()
            }
        } finally {
            SQLiteDatabase.deleteDatabase(file)
        }
    }

    @Test fun keepsSameDayReadingsWithTimesAndComments() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, WorkoutDatabase::class.java).build()
        try {
            val repository = LocalWorkoutRepository(db.workoutDao())
            repository.initialize()
            val csv = "Date,Time,Measurement,Value,Unit,Comment\n" +
                "2026-01-05,08:00:00,Body Weight,75,kgs,Morning\n" +
                "2026-01-05,19:00:00,Body Weight,165,lbs,Evening\n" +
                "2026-01-05,08:00:00,Waist,84,cm,\n"
            val preview = readFitNotesExport(csv.byteInputStream()) as FitNotesImport.Measurements
            assertEquals(FitNotesImportResult(3, 0), repository.importFitNotesMeasurements(preview.rows))
            assertEquals(FitNotesImportResult(0, 3), repository.importFitNotesMeasurements(preview.rows))

            val bodyWeight = repository.measurements(MeasurementType.BODY_WEIGHT_ID).first()
            assertEquals(listOf("19:00:00", "08:00:00"), bodyWeight.map { it.time })
            assertEquals(listOf("Evening", "Morning"), bodyWeight.map { it.comment })
            assertEquals(74.84274105, bodyWeight.first().value, 0.00001)
            val waist = repository.measurementTypes().first().single { it.name == "Waist" }
            assertEquals(84.0, repository.measurements(waist.id).first().single().value, 0.001)
            repository.deleteMeasurement(bodyWeight.first().id)
            assertEquals("Morning", repository.measurements(MeasurementType.BODY_WEIGHT_ID).first().single().comment)
        } finally {
            db.close()
        }
    }

    @Test fun importsUnitsAndDuplicateSetsOnceWithoutChangingExistingWorkouts() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, WorkoutDatabase::class.java).build()
        try {
            val repository = LocalWorkoutRepository(db.workoutDao())
            repository.initialize()
            val date = LocalDate.of(2026, 1, 5)
            val existing = WorkoutSet("local", "deadlift", date, weightKg = 80.0, reps = 5)
            repository.saveSet(existing)
            val header = "Date,Exercise,Category,Weight,Weight Unit,Reps,Distance,Distance Unit,Time,Comment"
            val set = "$date,Flat Barbell Bench Press,Chest,100,lbs,8,,,,\"Hard, \"\"but good\"\"\nDone\""
            val run = "$date,Running (Outdoor),Cardio,,,,1,mi,00:08:30,"
            val rows = readFitNotesCsv("$header\r\n$set\r\n$set\r\n$run\r\n".byteInputStream())
            assertEquals(FitNotesImportResult(3, 0), repository.importFitNotesSets(rows))
            assertEquals(FitNotesImportResult(0, 3), repository.importFitNotesSets(rows))
            val saved = repository.sets(date).first()
            assertEquals(4, saved.size)
            assertTrue(existing in saved)
            val bench = saved.filter { it.exerciseId == "catalogue-flat-barbell-bench-press" }
            assertEquals(2, bench.size)
            assertEquals(45.359237, bench.first().weightKg!!, 0.00001)
            assertEquals("Hard, \"but good\"\nDone", bench.first().note)
            val running = saved.single { it.distanceKm != null }
            assertEquals(1.609344, running.distanceKm!!, 0.00001)
            assertEquals(510, running.durationSeconds)
        } finally {
            db.close()
        }
    }
}
