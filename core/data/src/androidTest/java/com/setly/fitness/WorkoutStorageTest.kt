package com.setly.fitness

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.setly.fitness.data.LocalWorkoutRepository
import com.setly.fitness.data.WorkoutDatabase
import com.setly.fitness.domain.DailyTrainingTotals
import com.setly.fitness.domain.Exercise
import com.setly.fitness.domain.ExerciseType
import com.setly.fitness.domain.TrainingBreakdown
import com.setly.fitness.domain.WorkoutCopyDetails
import com.setly.fitness.domain.WorkoutGroup
import com.setly.fitness.domain.WorkoutSet
import com.setly.fitness.domain.WorkoutTiming
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

class WorkoutStorageTest {
    @Test fun workoutTransferHonorsMetadataChoicesAndKeepsDestinationComment() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, WorkoutDatabase::class.java).build()
        try {
            val repository = LocalWorkoutRepository(db.workoutDao())
            repository.initialize()
            val day = LocalDate.of(2026, 1, 5)
            val destination = day.plusDays(1)
            val exerciseId = "catalogue-flat-barbell-bench-press"
            val set = WorkoutSet("bench", exerciseId, day, weightKg = 50.0, reps = 8, note = "Set note")
            repository.saveSet(set)
            repository.saveWorkoutComment(day, "Source")
            repository.saveWorkoutComment(destination, "Destination")

            assertEquals(1, repository.copyWorkout(day, destination, setOf(set.id),
                details = WorkoutCopyDetails(setNotes = false, workoutComment = true)))
            assertEquals("", repository.sets(destination).first().single().note)
            assertEquals("Destination\n\nSource", repository.workoutComment(destination).first())
            assertEquals("Source", repository.workoutComment(day).first())

            val third = day.plusDays(2)
            assertEquals(1, repository.moveWorkout(day, third, setOf(set.id), includeComment = true))
            assertEquals("Source", repository.workoutComment(third).first())
            assertEquals("", repository.workoutComment(day).first())
            assertEquals("Set note", repository.sets(third).first().single().note)
        } finally {
            db.close()
        }
    }

    @Test fun transfersRecordedTimeWithSelectedSetsAndReplacesDestinationTime() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, WorkoutDatabase::class.java).build()
        try {
            val repository = LocalWorkoutRepository(db.workoutDao())
            val source = LocalDate.of(2026, 1, 10)
            val destination = source.plusDays(3)
            val olderDay = source.minusDays(1)
            val start = Instant.parse("2026-01-10T23:45:00Z")
            val end = Instant.parse("2026-01-11T00:30:00Z")
            val original = WorkoutTiming(source, start, end)
            repository.saveExercise(Exercise("timing", "Timed exercise", "Test", ExerciseType.REPS))
            repository.saveSet(WorkoutSet("selected", "timing", source, reps = 10))
            repository.saveSet(WorkoutSet("unselected", "timing", source, reps = 12))
            repository.saveWorkoutTiming(original)

            assertEquals(1, repository.copyWorkout(source, destination, setOf("selected")))
            assertNull(repository.workoutTiming(destination).first())
            assertEquals(0, repository.copyWorkout(source, olderDay, emptySet(), includeTime = true))
            assertNull(repository.workoutTiming(olderDay).first())

            repository.saveWorkoutTiming(WorkoutTiming(destination, Instant.EPOCH, Instant.EPOCH.plusSeconds(60)))
            assertEquals(1, repository.copyWorkout(source, destination, setOf("selected"), includeTime = true))
            assertEquals(WorkoutTiming(destination, start.plus(3, ChronoUnit.DAYS), end.plus(3, ChronoUnit.DAYS)),
                repository.workoutTiming(destination).first())
            assertEquals(original, repository.workoutTiming(source).first())

            assertEquals(1, repository.moveWorkout(source, olderDay, setOf("selected"), includeTime = true))
            assertEquals(WorkoutTiming(olderDay, start.minus(1, ChronoUnit.DAYS), end.minus(1, ChronoUnit.DAYS)),
                repository.workoutTiming(olderDay).first())
            assertNull(repository.workoutTiming(source).first())
            assertEquals(listOf("unselected"), repository.sets(source).first().map { it.id })
        } finally {
            db.close()
        }
    }

    @Test fun transferringSetsKeepsRunningTimersAndDoesNotLoseSourceTime() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, WorkoutDatabase::class.java).build()
        try {
            val repository = LocalWorkoutRepository(db.workoutDao())
            val source = LocalDate.of(2026, 1, 10)
            val destination = source.plusDays(1)
            repository.saveExercise(Exercise("timing", "Timed exercise", "Test", ExerciseType.REPS))
            repository.saveSet(WorkoutSet("selected", "timing", source, reps = 10))
            repository.startWorkoutTimer(source)
            val runningSource = repository.workoutTiming(source).first()
            assertEquals(1, repository.copyWorkout(source, destination, setOf("selected"), includeTime = true))
            assertNull(repository.workoutTiming(destination).first())
            assertEquals(runningSource, repository.workoutTiming(source).first())

            repository.stopWorkoutTimer(source)
            val recordedSource = repository.workoutTiming(source).first()
            repository.startWorkoutTimer(destination)
            val runningDestination = repository.workoutTiming(destination).first()
            assertEquals(1, repository.moveWorkout(source, destination, setOf("selected"), includeTime = true))
            assertEquals(recordedSource, repository.workoutTiming(source).first())
            assertEquals(runningDestination, repository.workoutTiming(destination).first())
        } finally {
            db.close()
        }
    }

    @Test fun copyAndMoveKeepGroupSettingsAndOnlyRemoveMembershipAfterTheLastSetMoves() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, WorkoutDatabase::class.java).build()
        try {
            val repository = LocalWorkoutRepository(db.workoutDao())
            val day = LocalDate.of(2026, 1, 10)
            val destination = day.plusDays(1)
            repository.saveExercise(Exercise("group-press", "Group press", "Test", ExerciseType.WEIGHT_REPS))
            repository.saveExercise(Exercise("group-row", "Group row", "Test", ExerciseType.WEIGHT_REPS))
            val press = WorkoutSet("press-first", "group-press", day, weightKg = 25.0, reps = 10)
            val row = WorkoutSet("row-first", "group-row", day, weightKg = 30.0, reps = 10)
            val secondPress = press.copy(id = "press-second")
            listOf(press, row, secondPress).forEach { repository.saveSet(it) }
            val group = WorkoutGroup("superset", day, "Pair", listOf(row.exerciseId, press.exerciseId),
                autoAdvance = false, startRestTimer = true, colourArgb = 0xFF3978BB.toInt())
            repository.saveWorkoutGroup(group)
            for (id in listOf("red-one", "red-two")) {
                repository.saveExercise(Exercise(id, id, "Test", ExerciseType.WEIGHT_REPS))
                repository.saveSet(WorkoutSet("$id-set", id, destination, weightKg = 20.0, reps = 8))
            }
            val red = WorkoutGroup("red", destination, "Pair", listOf("red-one", "red-two"), colourArgb = 0xFFD34A4A.toInt())
            repository.saveWorkoutGroup(red)

            assertEquals(1, repository.copyWorkout(day, destination, setOf(press.id)))
            val copied = repository.workoutGroups(destination).first().single { it.id != red.id }
            assertEquals(group.copy(id = copied.id, date = destination, exerciseIds = listOf(press.exerciseId)), copied)
            assertEquals(listOf(group), repository.workoutGroups(day).first())

            assertEquals(2, repository.moveWorkout(day, destination, setOf(press.id, row.id)))
            assertEquals(listOf(group.copy(exerciseIds = listOf(press.exerciseId))), repository.workoutGroups(day).first())
            assertEquals(setOf(red, copied.copy(exerciseIds = listOf(press.exerciseId, row.exerciseId))),
                repository.workoutGroups(destination).first().toSet())

            assertEquals(1, repository.moveWorkout(day, destination, setOf(secondPress.id)))
            assertTrue(repository.workoutGroups(day).first().isEmpty())
            assertEquals(6, repository.sets(destination).first().size)
        } finally { db.close() }
    }

    @Test fun copiesOnlySelectedLiveSetsAndKeepsDestination() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, WorkoutDatabase::class.java).build()
        try {
            val repository = LocalWorkoutRepository(db.workoutDao())
            repository.initialize()
            val date = LocalDate.of(2026, 1, 10)
            assertEquals(0, repository.copyWorkout(date.minusDays(2), date))
            repository.saveSet(WorkoutSet("older", "catalogue-flat-barbell-bench-press", date.minusDays(4), weightKg = 10.0, reps = 5))
            val source = WorkoutSet("source", "catalogue-flat-barbell-bench-press", date.minusDays(5), weightKg = 50.0, reps = 8, note = "Retain note", routinePlanned = true)
            repository.saveSet(source)
            val excluded = source.copy(id = "excluded", reps = 4)
            repository.saveSet(excluded)
            repository.saveSet(source.copy(id = "deleted"))
            repository.deleteSet("deleted")
            repository.saveSet(source.copy(id = "future", date = date.plusDays(1)))
            val destination = source.copy(id = "destination", date = date, reps = 3)
            repository.saveSet(destination)
            assertEquals(1, repository.copyWorkout(source.date, date, setOf(source.id, "deleted", "future")))
            val result = repository.sets(date).first()
            assertEquals(2, result.size)
            assertTrue(destination in result)
            val copied = result.single { it.id != destination.id }
            assertNotEquals(source.id, copied.id)
            assertEquals(source.weightKg, copied.weightKg)
            assertEquals(source.note, copied.note)
            assertFalse(copied.completed)
            assertFalse(copied.routinePlanned)
            assertEquals(setOf(source, excluded), repository.sets(source.date).first().toSet())
        } finally { db.close() }
    }

    @Test fun movesSelectedSetsWithoutChangingTheirIdentityOrOtherDays() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, WorkoutDatabase::class.java).build()
        try {
            val repository = LocalWorkoutRepository(db.workoutDao())
            repository.initialize()
            val sourceDay = LocalDate.of(2026, 1, 10)
            val destinationDay = sourceDay.plusDays(2)
            val selected = WorkoutSet(
                "selected", "catalogue-flat-barbell-bench-press", sourceDay,
                weightKg = 50.0, reps = 8, note = "Keep this note", completed = false
            )
            val remaining = selected.copy(id = "remaining")
            val deleted = selected.copy(id = "deleted")
            val otherDay = selected.copy(id = "other-day", date = sourceDay.minusDays(1))
            val existing = selected.copy(id = "existing", date = destinationDay, completed = true)
            listOf(selected, remaining, deleted, otherDay, existing).forEach { repository.saveSet(it) }
            repository.deleteSet(deleted.id)

            val count = repository.moveWorkout(
                sourceDay, destinationDay, setOf(selected.id, deleted.id, otherDay.id)
            )

            assertEquals(1, count)
            assertEquals(listOf(remaining), repository.sets(sourceDay).first())
            assertEquals(listOf(otherDay), repository.sets(otherDay.date).first())
            assertEquals(
                setOf(existing, selected.copy(date = destinationDay)),
                repository.sets(destinationDay).first().toSet()
            )
        } finally { db.close() }
    }

    @Test fun analysisCombinesExercisesAndExcludesPendingDeletedAndOutOfRangeSets() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, WorkoutDatabase::class.java).build()
        try {
            val repository = LocalWorkoutRepository(db.workoutDao())
            repository.initialize()
            val day = LocalDate.of(2026, 1, 5)
            val bench = WorkoutSet("logged", "catalogue-flat-barbell-bench-press", day, weightKg = 50.0, reps = 8)
            repository.saveSet(bench)
            repository.saveSet(WorkoutSet("deadlift", "deadlift", day, weightKg = 100.0, reps = 5))
            repository.saveSet(bench.copy(id = "pending", completed = false))
            repository.saveSet(bench.copy(id = "deleted"))
            repository.deleteSet("deleted")
            repository.saveSet(bench.copy(id = "future", date = day.plusDays(1)))
            repository.saveWorkoutTiming(WorkoutTiming(day, Instant.EPOCH, Instant.EPOCH.plusSeconds(90)))

            assertEquals(listOf(DailyTrainingTotals(day, 2, 13, 900.0, 90.0)),
                repository.trainingTotals(day, day, null, null).first())
            assertEquals(listOf(DailyTrainingTotals(day, 1, 8, 400.0, 90.0)),
                repository.trainingTotals(null, day, "Chest", bench.exerciseId).first())
            assertTrue(repository.trainingTotals(null, day, "Back", bench.exerciseId).first().isEmpty())
            assertEquals(listOf(TrainingBreakdown("Chest", 1, 1, 8, 400.0)),
                repository.trainingBreakdown(null, day, "Chest", null, byExercise = false).first())
            assertEquals(listOf(TrainingBreakdown("Flat Barbell Bench Press", 1, 1, 8, 400.0)),
                repository.trainingBreakdown(null, day, "Chest", null, byExercise = true).first())
        } finally { db.close() }
    }

    @Test fun persistsEditsAndExcludesDeletedSetsFromHistory() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, WorkoutDatabase::class.java).build()
        try {
            val repository = LocalWorkoutRepository(db.workoutDao())
            repository.initialize()
            val exercises = repository.exercises().first()
            repository.initialize()
            assertEquals(exercises, repository.exercises().first())

            val date = LocalDate.of(2026, 1, 1)
            val set = WorkoutSet("test-set", "catalogue-flat-barbell-bench-press", date, weightKg = 50.0, reps = 8, note = "Test")
            repository.saveSet(set)
            assertEquals(set, repository.sets(date).first().single())
            assertTrue(repository.sets(date.plusDays(1)).first().isEmpty())

            val edited = set.copy(weightKg = 55.0, completed = false)
            repository.saveSet(edited)
            assertEquals(edited, repository.history("catalogue-flat-barbell-bench-press").first().single())
            repository.deleteSet(set.id)
            assertTrue(repository.sets(date).first().isEmpty())
            assertTrue(repository.history("catalogue-flat-barbell-bench-press").first().isEmpty())
        } finally { db.close() }
    }
}
