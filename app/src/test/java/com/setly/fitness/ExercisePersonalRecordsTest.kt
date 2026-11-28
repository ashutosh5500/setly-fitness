package com.setly.fitness

import com.setly.fitness.domain.Exercise
import com.setly.fitness.domain.ExerciseType
import com.setly.fitness.domain.WorkoutSet
import com.setly.fitness.domain.exercisePersonalRecords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class ExercisePersonalRecordsTest {
    @Test fun recordsUseCompletedSetsAndDistinguishRepBestsFromEstimates() {
        val exercise = Exercise("press", "Press", "Chest", ExerciseType.WEIGHT_REPS)
        val date = LocalDate.of(2026, 1, 8)
        val first = WorkoutSet("first", exercise.id, date, weightKg = 50.0, reps = 8, createdAt = 1)
        val sets = listOf(
            first.copy(id = "tie", createdAt = 2),
            first.copy(id = "pending", weightKg = 100.0, completed = false),
            first.copy(id = "other", exerciseId = "row", weightKg = 150.0),
            first.copy(id = "lower-reps", weightKg = 45.0, reps = 6, createdAt = 3),
            first.copy(id = "improved", weightKg = 55.0, createdAt = 4),
            first
        )
        val records = exercisePersonalRecords(exercise, sets)
        assertEquals(listOf("first", "lower-reps", "improved"), records.map { it.set.id })
        assertNull(records[1].estimatedBestKg)
        assertNotNull(records.last().estimatedBestKg)
    }
}
