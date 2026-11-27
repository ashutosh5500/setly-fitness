package com.setly.fitness.domain

import java.time.LocalDate
import java.util.UUID

enum class ExerciseGoalMetric(val fitNotesId: Int, val graphMetric: GraphMetric, val cumulative: Boolean = false) {
    MAX_WEIGHT(0, GraphMetric.MAX_WEIGHT),
    MAX_REPS(1, GraphMetric.MAX_REPS),
    TOTAL_VOLUME(2, GraphMetric.WORKOUT_VOLUME, true),
    TOTAL_REPS(3, GraphMetric.WORKOUT_REPS, true),
    MAX_DISTANCE(4, GraphMetric.MAX_DISTANCE),
    MAX_DURATION(5, GraphMetric.MAX_TIME),
    TOTAL_DISTANCE(6, GraphMetric.WORKOUT_DISTANCE, true),
    TOTAL_DURATION(7, GraphMetric.WORKOUT_TIME, true),
    WEIGHT_AND_REPS(8, GraphMetric.MAX_WEIGHT),
    ESTIMATED_1RM(9, GraphMetric.ESTIMATED_ONE_REP_MAX),
    MAX_VOLUME(10, GraphMetric.MAX_VOLUME),
    MAX_WORKOUT_VOLUME(11, GraphMetric.WORKOUT_VOLUME),
    MAX_WORKOUT_REPS(12, GraphMetric.WORKOUT_REPS),
    MAX_WORKOUT_DISTANCE(13, GraphMetric.WORKOUT_DISTANCE),
    MAX_WORKOUT_DURATION(14, GraphMetric.WORKOUT_TIME);

    fun supports(type: ExerciseType): Boolean =
        graphMetric.supports(type) && (this != WEIGHT_AND_REPS || LogField.REPS in type.fields)
}

data class ExerciseGoal(
    val exerciseId: String,
    val metric: ExerciseGoalMetric,
    val target: Double,
    val startDate: LocalDate? = null,
    val targetDate: LocalDate? = null,
    val minimumReps: Int? = null,
    val title: String = "",
    val id: String = UUID.randomUUID().toString()
) {
    init {
        require(target.isFinite() && target > 0)
        require(startDate == null || targetDate == null || startDate <= targetDate)
        require(metric != ExerciseGoalMetric.WEIGHT_AND_REPS || (minimumReps ?: 0) > 0)
    }

    fun progress(exercise: Exercise, history: List<WorkoutSet>, asOf: LocalDate): Double {
        if (exercise.id != exerciseId || !metric.supports(exercise.type)) return 0.0
        val end = targetDate?.let { minOf(it, asOf) } ?: asOf
        if (startDate != null && startDate > end) return 0.0
        val applicable = if (metric == ExerciseGoalMetric.WEIGHT_AND_REPS) {
            history.filter { (it.reps ?: 0) >= checkNotNull(minimumReps) }
        } else history
        val points = exerciseGraph(exercise, applicable, metric.graphMetric, startDate, end).points
        return if (metric.cumulative) points.sumOf { it.value } else points.maxOfOrNull { it.value } ?: 0.0
    }
}
