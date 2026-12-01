package com.setly.fitness

import com.setly.fitness.domain.Exercise
import com.setly.fitness.domain.ExerciseType
import com.setly.fitness.domain.LogField
import com.setly.fitness.domain.WorkoutSet
import com.setly.fitness.domain.validateSet
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class WorkoutValidationTest {
    private val exercise = Exercise("test", "Test", "Test", ExerciseType.WEIGHT_REPS)
    private val set = WorkoutSet("set", "test", LocalDate.of(2026, 1, 1), weightKg = 20.0, reps = 10)

    @Test fun validatesEveryTrackingCombination() {
        ExerciseType.entries.forEach { type ->
            assertTrue(type.name, validateSet(exercise.copy(type = type),
                set.copy(distanceKm = 1.5, durationSeconds = 60)))
            type.fields.forEach { field ->
                val missing = when (field) {
                    LogField.WEIGHT -> set.copy(weightKg = null, distanceKm = 1.5, durationSeconds = 60)
                    LogField.REPS -> set.copy(reps = null, distanceKm = 1.5, durationSeconds = 60)
                    LogField.DISTANCE -> set.copy(durationSeconds = 60)
                    LogField.TIME -> set.copy(distanceKm = 1.5)
                }
                assertFalse("$type requires $field", validateSet(exercise.copy(type = type), missing))
            }
        }
    }

    @Test fun rejectsNonFiniteAndNegativeValues() {
        listOf(Double.NaN, Double.POSITIVE_INFINITY, -1.0).forEach {
            assertFalse(validateSet(exercise, set.copy(weightKg = it)))
        }
        assertFalse(validateSet(exercise, set.copy(weightKg = 0.0, reps = 0)))
        assertFalse(validateSet(exercise, set.copy(reps = -1)))
        assertFalse(validateSet(exercise, set.copy(exerciseId = "other")))
    }

    @Test fun acceptsOnePositiveFieldWithZeroInTheOther() {
        assertTrue(validateSet(exercise, set.copy(reps = 0)))
        assertTrue(validateSet(exercise, set.copy(weightKg = 0.0)))
    }
}
