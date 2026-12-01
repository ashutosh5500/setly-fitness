package com.setly.fitness

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.setly.fitness.data.LocalWorkoutRepository
import com.setly.fitness.data.WorkoutBackup
import com.setly.fitness.data.WorkoutDatabase
import com.setly.fitness.domain.Exercise
import com.setly.fitness.domain.ExerciseType
import com.setly.fitness.domain.RoutineExercise
import com.setly.fitness.domain.RoutineGroup
import com.setly.fitness.domain.RoutineStartMode
import com.setly.fitness.domain.RoutineTarget
import com.setly.fitness.domain.WorkoutSet
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.time.LocalDate

class RoutineEditingTest {
    @Test fun duplicatesRoutineAndMovesAnExerciseWithoutMutatingTheOriginal() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, WorkoutDatabase::class.java).build()
        try {
            val repository = LocalWorkoutRepository(database.workoutDao())
            repository.saveExercise(Exercise("press", "Press", "Test", ExerciseType.WEIGHT_REPS))
            repository.saveExercise(Exercise("row", "Row", "Test", ExerciseType.WEIGHT_REPS))
            repository.saveRoutine("routine", "Strength")
            repository.updateRoutineNotes("routine", "Lift steadily")
            repository.saveRoutineDay("routine", "first", "Day A")
            repository.saveRoutineDay("routine", "second", "Day B")
            val targets = listOf(RoutineTarget(50.0, 8), RoutineTarget(55.0, 6))
            repository.saveRoutineExercise("first", RoutineExercise("a", "press", 2, RoutineTarget(),
                targets, RoutineStartMode.TARGETS))
            repository.saveRoutineExercise("first", RoutineExercise("b", "row", 1, RoutineTarget(),
                startMode = RoutineStartMode.MANUAL))
            repository.saveRoutineGroup("first", RoutineGroup("pair", "Pair", listOf("row", "press"),
                autoAdvance = false, startRestTimer = true, colourArgb = 0xFF8866CC.toInt()))

            val original = repository.routines().first().single()
            val copyId = repository.duplicateRoutine(original.id, "Copy")
            val copy = repository.routines().first().single { it.id == copyId }
            assertEquals(original.notes, copy.notes)
            assertEquals(original.days.map { it.name }, copy.days.map { it.name })
            val day = copy.days.first()
            assertNotEquals("first", day.id)
            assertEquals(listOf("press", "row"), day.exercises.map { it.exerciseId })
            val press = day.exercises.first()
            assertNotEquals("a", press.id)
            assertEquals(targets, press.setTargets)
            assertEquals(RoutineStartMode.TARGETS, press.startMode)
            val group = day.groups.single()
            assertNotEquals("pair", group.id)
            assertEquals(original.days.first().groups.single().copy(id = group.id), group)

            repository.moveExerciseToRoutineDay(press.id, copy.days.last().id)
            repository.updateRoutineNotes(copyId, "Edited copy")
            val routines = repository.routines().first()
            assertEquals(original, routines.single { it.id == original.id })
            val updated = routines.single { it.id == copyId }
            assertEquals("Edited copy", updated.notes)
            assertEquals(press, updated.days.last().exercises.single())
            assertEquals(listOf("row"), updated.days.first().groups.single().exerciseIds)
            assertTrue(updated.days.last().groups.isEmpty())
        } finally {
            database.close()
        }
    }

    @Test fun importsLoggedExercisesAndStartsAMixedRoutine() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, WorkoutDatabase::class.java).build()
        try {
            val repository = LocalWorkoutRepository(database.workoutDao())
            val date = LocalDate.of(2026, 11, 28)
            val past = date.minusDays(1)
            for (id in listOf("manual", "previous", "targets", "no-history")) {
                repository.saveExercise(Exercise(id, id, "Test", ExerciseType.WEIGHT_REPS))
            }
            repository.saveRoutine("routine", "Mixed")
            repository.saveRoutineDay("routine", "day", "Mixed day")
            repository.saveRoutineExercise("day", RoutineExercise("m", "manual", 3, RoutineTarget(),
                startMode = RoutineStartMode.MANUAL))
            repository.saveRoutineExercise("day", RoutineExercise("t", "targets", 2, RoutineTarget(),
                listOf(RoutineTarget(weightKg = 60.0), RoutineTarget(reps = 4)), RoutineStartMode.TARGETS))
            repository.saveRoutineExercise("day", RoutineExercise("n", "no-history", 3, RoutineTarget(),
                startMode = RoutineStartMode.PREVIOUS))
            repository.saveSet(WorkoutSet("prev", "previous", past, weightKg = 15.0, reps = 12))
            repository.saveSet(WorkoutSet("first-target", "targets", past, weightKg = 30.0, reps = 10, createdAt = 100))
            repository.saveSet(WorkoutSet("next-target", "targets", past, weightKg = 40.0, reps = 8, createdAt = 101))
            assertEquals(1, repository.addRoutineExercisesFromWorkout("day", past))
            assertEquals(0, repository.addRoutineExercisesFromWorkout("day", past))
            val previous = repository.routines().first().single().days.single().exercises.last()
            assertEquals(RoutineStartMode.PREVIOUS, previous.startMode)

            repository.startRoutineDay("day", date, RoutineStartMode.TEMPLATE)
            val sets = repository.sets(date).first().groupBy { it.exerciseId }
            val manual = sets.getValue("manual").single()
            assertNull(manual.weightKg)
            assertNull(manual.reps)
            val firstTime = sets.getValue("no-history").single()
            assertNull(firstTime.weightKg)
            assertNull(firstTime.reps)
            assertEquals(listOf(60.0 to null, null to 4),
                sets.getValue("targets").map { it.weightKg to it.reps })
            val copied = sets.getValue("previous").single()
            assertEquals(15.0, copied.weightKg)
            assertEquals(12, copied.reps)
            assertTrue(sets.values.flatten().all { it.routinePlanned && !it.completed })
            val (first, second) = sets.getValue("targets")
            repository.saveSet(first.copy(weightKg = 61.0, reps = 9, completed = true))
            repository.saveSet(second.copy(weightKg = 44.0, reps = 5, completed = true))
            repository.saveSet(WorkoutSet("unrelated", "targets", date.plusDays(1), weightKg = 99.0, reps = 99))

            repository.initialize()
            val backup = WorkoutBackup(database)
            val output = ByteArrayOutputStream()
            backup.export { output }
            val snapshot = backup.inspect { output.toByteArray().inputStream() }
            backup.restore(snapshot)

            val nextDate = date.plusDays(2)
            repository.startRoutineDay("day", nextDate, RoutineStartMode.TEMPLATE)
            val repeated = repository.sets(nextDate).first().filter { it.exerciseId == "targets" }
            assertEquals(listOf(60.0 to 9, 44.0 to 4), repeated.map { it.weightKg to it.reps })
        } finally {
            database.close()
        }
    }
}
