package com.setly.fitness

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.setly.fitness.data.*
import com.setly.fitness.domain.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class WorkoutStorageTest {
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
            val set = WorkoutSet("test-set", "bench-press", date, weightKg = 50.0, reps = 8, note = "Test")
            repository.saveSet(set)
            assertEquals(set, repository.sets(date).first().single())
            assertTrue(repository.sets(date.plusDays(1)).first().isEmpty())

            val edited = set.copy(weightKg = 55.0, completed = false)
            repository.saveSet(edited)
            assertEquals(edited, repository.history("bench-press").first().single())
            repository.deleteSet(set.id)
            assertTrue(repository.sets(date).first().isEmpty())
            assertTrue(repository.history("bench-press").first().isEmpty())
        } finally { db.close() }
    }
}
