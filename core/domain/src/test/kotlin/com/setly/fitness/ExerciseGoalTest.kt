package com.setly.fitness

import com.setly.fitness.domain.Exercise
import com.setly.fitness.domain.ExerciseGoal
import com.setly.fitness.domain.ExerciseGoalMetric
import com.setly.fitness.domain.ExerciseType
import com.setly.fitness.domain.WorkoutSet
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class ExerciseGoalTest {
    private val day = LocalDate.of(2026, 1, 5)
    private val exercise = Exercise("bench", "Bench Press", "Chest", ExerciseType.WEIGHT_REPS)

    @Test fun comparesCumulativeAndBestWorkoutProgressWithinGoalDates() {
        val set = WorkoutSet("first", exercise.id, day, weightKg = 50.0, reps = 5)
        val history = listOf(set, set.copy(id = "second", reps = 3), set.copy(id = "third", date = day.plusDays(1)),
            set.copy(id = "before", date = day.minusDays(1)), set.copy(id = "after", date = day.plusDays(2)),
            set.copy(id = "planned", reps = 20, completed = false))
        val goal = ExerciseGoal(exercise.id, ExerciseGoalMetric.TOTAL_REPS, 20.0, day, day.plusDays(1))
        assertEquals(13.0, goal.progress(exercise, history, day.plusDays(2)), 0.0)
        assertEquals(8.0, goal.copy(metric = ExerciseGoalMetric.MAX_WORKOUT_REPS)
            .progress(exercise, history, day.plusDays(2)), 0.0)
    }

    @Test fun countsWeightOnlyOnSetsThatMeetTheRepTarget() {
        val set = WorkoutSet("heavy", exercise.id, day, weightKg = 100.0, reps = 3)
        val history = listOf(set, set.copy(id = "lower", weightKg = 85.0, reps = 6))
        val goal = ExerciseGoal(exercise.id, ExerciseGoalMetric.WEIGHT_AND_REPS, 90.0, minimumReps = 5)
        assertEquals(85.0, goal.progress(exercise, history, day), 0.0)
    }
}
