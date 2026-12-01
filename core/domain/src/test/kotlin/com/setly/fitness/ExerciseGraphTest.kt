package com.setly.fitness

import com.setly.fitness.domain.Exercise
import com.setly.fitness.domain.ExerciseType
import com.setly.fitness.domain.GraphGrouping
import com.setly.fitness.domain.GraphMetric
import com.setly.fitness.domain.GraphPoint
import com.setly.fitness.domain.WorkoutSet
import com.setly.fitness.domain.exerciseGraph
import com.setly.fitness.domain.trendLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ExerciseGraphTest {
    private val exercise = Exercise("bench", "Bench", "Chest", ExerciseType.WEIGHT_REPS)
    private val day = LocalDate.of(2026, 1, 1)
    private fun set(id: String, date: LocalDate, weight: Double, reps: Int) =
        WorkoutSet(id, exercise.id, date, weightKg = weight, reps = reps)

    @Test fun distinguishesMaxSetVolumeFromWorkoutVolume() {
        val sets = listOf(set("a", day, 100.0, 5), set("b", day, 80.0, 10),
            set("incomplete", day, 1000.0, 10).copy(completed = false),
            set("another-exercise", day, 2000.0, 10).copy(exerciseId = "other"))
        assertEquals(800.0, exerciseGraph(exercise, sets, GraphMetric.MAX_VOLUME).points.single().value, .001)
        assertEquals(1300.0, exerciseGraph(exercise, sets, GraphMetric.WORKOUT_VOLUME).points.single().value, .001)
    }

    @Test fun recordsUseHistoryBeforeDateFilterAndRejectTies() {
        val sets = listOf(set("a", day, 100.0, 5), set("b", day.plusDays(1), 90.0, 5),
            set("c", day.plusDays(2), 100.0, 5), set("d", day.plusDays(3), 105.0, 5),
            set("e", day.plusDays(3), 80.0, 10))
        val graph = exerciseGraph(exercise, sets, GraphMetric.PERSONAL_RECORDS, start = day.plusDays(1))
        assertEquals(2, graph.series.size)
        assertEquals(listOf(GraphPoint(day.plusDays(3), 105.0)), graph.series.first { it.label == "5 reps" }.points)
    }

    @Test fun repCurvesKeepDailyMaximumAndApplyRepFilter() {
        val sets = listOf(set("a", day, 100.0, 5), set("b", day, 110.0, 5), set("c", day, 80.0, 10))
        val graph = exerciseGraph(exercise, sets, GraphMetric.WEIGHT_FOR_REPS, repCounts = setOf(5))
        assertEquals("5 reps", graph.series.single().label)
        assertEquals(110.0, graph.points.single().value, .001)
    }

    @Test fun includesDateEndpointsAndGroupsAcrossYearBoundary() {
        val sets = listOf(set("a", day, 20.0, 5), set("b", day.plusDays(1), 20.0, 10),
            set("c", day.plusDays(4), 20.0, 12))
        val graph = exerciseGraph(exercise, sets, GraphMetric.WORKOUT_REPS, day, day.plusDays(1), GraphGrouping.WEEK)
        assertEquals(LocalDate.of(2025, 12, 29), graph.points.single().date)
        assertEquals(15.0, graph.points.single().value, .001)
        assertEquals(2.0, exerciseGraph(exercise, sets, GraphMetric.WORKOUTS, day, day.plusDays(1), GraphGrouping.WEEK).points.single().value, .001)
    }

    @Test fun speedAndPaceUseBestPerformanceAndIgnoreZeroDivisors() {
        val run = exercise.copy(type = ExerciseType.DISTANCE_TIME)
        val sets = listOf(
            WorkoutSet("a", run.id, day, distanceKm = 5.0, durationSeconds = 1800),
            WorkoutSet("b", run.id, day, distanceKm = 5.0, durationSeconds = 1500),
            WorkoutSet("distance-only", run.id, day, distanceKm = 5.0, durationSeconds = 0),
            WorkoutSet("time-only", run.id, day, distanceKm = 0.0, durationSeconds = 60))
        assertEquals(12.0, exerciseGraph(run, sets, GraphMetric.MAX_SPEED).points.single().value, .001)
        assertEquals(5.0, exerciseGraph(run, sets, GraphMetric.MAX_PACE).points.single().value, .001)
        assertTrue(exerciseGraph(run, sets, GraphMetric.WORKOUT_VOLUME).series.isEmpty())
    }

    @Test fun trendUsesElapsedDays() {
        val points = listOf(GraphPoint(day, 10.0), GraphPoint(day.plusDays(1), 12.0), GraphPoint(day.plusDays(10), 30.0))
        assertEquals(listOf(points.first(), points.last()), trendLine(points))
        assertTrue(trendLine(listOf(points.first())).isEmpty())
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsReversedDates() {
        exerciseGraph(exercise, emptyList(), GraphMetric.MAX_WEIGHT, day.plusDays(1), day)
    }
}
