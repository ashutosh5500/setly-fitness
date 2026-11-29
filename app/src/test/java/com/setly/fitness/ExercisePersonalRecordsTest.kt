package com.setly.fitness

import com.setly.fitness.domain.Exercise
import com.setly.fitness.domain.ExerciseType
import com.setly.fitness.domain.WorkoutSet
import com.setly.fitness.domain.exercisePersonalRecords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
        assertEquals(listOf("first", "improved"), records.map { it.set.id })
        assertNotNull(records.last().estimatedBestKg)
    }

    @Test fun estimatesMatchObservedSixRepBestSet() {
        val maximum = requireNotNull(com.setly.fitness.domain.estimatedOneRepMax(62.5, 6))
        val estimates = com.setly.fitness.domain.estimatedRepMaxes(maximum).toMap()
        assertEquals(15, estimates.size)
        assertEquals(72.5, estimates[1])
        assertEquals(70.5, estimates[2])
        assertEquals(62.5, estimates[6])
        assertEquals(48.0, estimates[15])
    }

    @Test fun equalSetsOnDifferentDatesUseTheEarlierWorkout() {
        val exercise = Exercise("press", "Press", "Chest", ExerciseType.WEIGHT_REPS)
        val date = LocalDate.of(2026, 11, 29)
        val later = WorkoutSet("logged-first", exercise.id, date, weightKg = 62.5, reps = 6, createdAt = 1)
        val earlier = later.copy(id = "backdated", date = date.minusDays(1), createdAt = 2)
        val history = listOf(later, earlier)

        val records = exercisePersonalRecords(exercise, history)
        assertEquals(listOf(earlier), records.map { it.set })
        assertNotNull(records.single().estimatedBestKg)
        assertEquals(List(6) { earlier }, com.setly.fitness.domain.actualRepMaxes(exercise, history).map { it.second })
    }

    @Test fun heavierSetsCountTowardEveryLowerRepMaximum() {
        val exercise = Exercise("press", "Press", "Chest", ExerciseType.WEIGHT_REPS)
        val date = LocalDate.of(2026, 1, 8)
        val seven = WorkoutSet("seven", exercise.id, date, weightKg = 60.0, reps = 7, createdAt = 1)
        val dominated = seven.copy(id = "dominated", reps = 6, createdAt = 2)
        val six = dominated.copy(id = "six", weightKg = 62.5, createdAt = 3)
        val eight = seven.copy(id = "eight", reps = 8, createdAt = 4)
        val sets = listOf(eight, dominated, seven, six)
        val actual = exercisePersonalRecords(exercise, sets).filter { it.actualBest }
        assertEquals(listOf("seven", "six", "eight"), actual.map { it.set.id })

        val maxes = com.setly.fitness.domain.actualRepMaxes(exercise, sets)
        assertEquals((1..8).toList(), maxes.map { it.first })
        assertEquals(List(6) { "six" } + listOf("seven", "eight"), maxes.map { it.second.id })
    }
}
